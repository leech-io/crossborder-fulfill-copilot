"""DDD 基础设施层 · Redis 持久化 LangGraph Checkpointer 与公网单 IP 限流器。

核心价值：
1. RedisCheckpointSaver 继承 LangGraph 官方 BaseCheckpointSaver，使用标准 Redis
   Hash/SortedSet 命令把状态机断点、metadata 和 pending writes 持久化进 Redis 8.4；
   即使 Python 进程重启或容器重建，仍可按 thread_id 从中断点无缝恢复 HITL 人工审批。
2. RedisIpRateLimiter 基于 Redis INCR + EXPIRE 实现单 IP 每分钟限流（默认 10 次/分钟），
   保护公网部署后的后端与大模型额度不被恶意脚本刷爆。
"""

from __future__ import annotations

import base64
import json
import time
from collections.abc import AsyncIterator, Iterator, Sequence
from typing import Any

import redis
from langchain_core.runnables import RunnableConfig
from langgraph.checkpoint.base import (
    WRITES_IDX_MAP,
    BaseCheckpointSaver,
    ChannelVersions,
    Checkpoint,
    CheckpointMetadata,
    CheckpointTuple,
    get_checkpoint_id,
)


def _encode_typed(serde: Any, value: Any) -> dict[str, str]:
    type_tag, raw_bytes = serde.dumps_typed(value)
    return {
        "type": type_tag,
        "data": base64.b64encode(raw_bytes).decode("ascii"),
    }


def _decode_typed(serde: Any, payload: dict[str, str]) -> Any:
    raw_bytes = base64.b64decode(payload["data"].encode("ascii"))
    return serde.loads_typed((payload["type"], raw_bytes))


class RedisCheckpointSaver(BaseCheckpointSaver):
    """基于标准 Redis 命令的 LangGraph 持久化 Checkpointer（兼容真实 Redis 8.4 与 fakeredis）。"""

    def __init__(
        self,
        redis_client: redis.Redis,
        *,
        key_prefix: str = "copilot:lg:ckpt",
        ttl_seconds: int = 86400,
    ) -> None:
        super().__init__()
        self._redis = redis_client
        self._prefix = key_prefix
        self._ttl_seconds = ttl_seconds

    @classmethod
    def from_url(cls, redis_url: str, *, ttl_seconds: int = 86400) -> "RedisCheckpointSaver":
        client = redis.Redis.from_url(redis_url, decode_responses=False)
        return cls(client, ttl_seconds=ttl_seconds)

    def _checkpoints_key(self, thread_id: str, checkpoint_ns: str) -> str:
        return f"{self._prefix}:data:{thread_id}:{checkpoint_ns}"

    def _order_key(self, thread_id: str, checkpoint_ns: str) -> str:
        return f"{self._prefix}:order:{thread_id}:{checkpoint_ns}"

    def _writes_key(self, thread_id: str, checkpoint_ns: str, checkpoint_id: str) -> str:
        return f"{self._prefix}:writes:{thread_id}:{checkpoint_ns}:{checkpoint_id}"

    def put(
        self,
        config: RunnableConfig,
        checkpoint: Checkpoint,
        metadata: CheckpointMetadata,
        new_versions: ChannelVersions,
    ) -> RunnableConfig:
        del new_versions
        configurable = config["configurable"]
        thread_id = str(configurable["thread_id"])
        checkpoint_ns = str(configurable.get("checkpoint_ns", ""))
        checkpoint_id = str(checkpoint["id"])
        parent_checkpoint_id = configurable.get("checkpoint_id")

        envelope = json.dumps(
            {
                "checkpoint": _encode_typed(self.serde, checkpoint),
                "metadata": _encode_typed(self.serde, metadata),
                "parent_checkpoint_id": str(parent_checkpoint_id) if parent_checkpoint_id else None,
            },
            ensure_ascii=False,
        ).encode("utf-8")

        data_key = self._checkpoints_key(thread_id, checkpoint_ns)
        order_key = self._order_key(thread_id, checkpoint_ns)

        pipe = self._redis.pipeline()
        pipe.hset(data_key, checkpoint_id, envelope)
        pipe.zadd(order_key, {checkpoint_id: time.time()})
        pipe.expire(data_key, self._ttl_seconds)
        pipe.expire(order_key, self._ttl_seconds)
        pipe.execute()

        return {
            "configurable": {
                "thread_id": thread_id,
                "checkpoint_ns": checkpoint_ns,
                "checkpoint_id": checkpoint_id,
            }
        }

    def put_writes(
        self,
        config: RunnableConfig,
        writes: Sequence[tuple[str, Any]],
        task_id: str,
        task_path: str = "",
    ) -> None:
        del task_path
        configurable = config["configurable"]
        thread_id = str(configurable["thread_id"])
        checkpoint_ns = str(configurable.get("checkpoint_ns", ""))
        checkpoint_id = str(configurable["checkpoint_id"])

        writes_key = self._writes_key(thread_id, checkpoint_ns, checkpoint_id)
        pipe = self._redis.pipeline()
        for idx, (channel, value) in enumerate(writes):
            write_idx = WRITES_IDX_MAP.get(channel, idx)
            field = f"{task_id}:{write_idx}"
            payload = json.dumps(
                {
                    "task_id": task_id,
                    "idx": write_idx,
                    "channel": channel,
                    "value": _encode_typed(self.serde, value),
                },
                ensure_ascii=False,
            ).encode("utf-8")
            if write_idx >= 0:
                pipe.hsetnx(writes_key, field, payload)
            else:
                pipe.hset(writes_key, field, payload)
        pipe.expire(writes_key, self._ttl_seconds)
        pipe.execute()

    def get_tuple(self, config: RunnableConfig) -> CheckpointTuple | None:
        configurable = config["configurable"]
        thread_id = str(configurable["thread_id"])
        checkpoint_ns = str(configurable.get("checkpoint_ns", ""))
        requested_id = get_checkpoint_id(config)

        data_key = self._checkpoints_key(thread_id, checkpoint_ns)
        order_key = self._order_key(thread_id, checkpoint_ns)

        if requested_id:
            checkpoint_id = str(requested_id)
        else:
            latest = self._redis.zrevrange(order_key, 0, 0)
            if not latest:
                return None
            raw_id = latest[0]
            checkpoint_id = raw_id.decode("utf-8") if isinstance(raw_id, bytes) else str(raw_id)

        raw_envelope = self._redis.hget(data_key, checkpoint_id)
        if not raw_envelope:
            return None

        parsed = json.loads(raw_envelope.decode("utf-8") if isinstance(raw_envelope, bytes) else raw_envelope)
        checkpoint = _decode_typed(self.serde, parsed["checkpoint"])
        metadata = _decode_typed(self.serde, parsed["metadata"])
        parent_id = parsed.get("parent_checkpoint_id")

        writes_key = self._writes_key(thread_id, checkpoint_ns, checkpoint_id)
        raw_writes = self._redis.hgetall(writes_key)
        decoded_writes: list[tuple[int, str, str, Any]] = []
        for raw_val in raw_writes.values():
            item = json.loads(raw_val.decode("utf-8") if isinstance(raw_val, bytes) else raw_val)
            decoded_writes.append(
                (
                    int(item["idx"]),
                    str(item["task_id"]),
                    str(item["channel"]),
                    _decode_typed(self.serde, item["value"]),
                )
            )
        decoded_writes.sort(key=lambda entry: entry[0])
        pending_writes = [(task_id, channel, val) for _, task_id, channel, val in decoded_writes]

        parent_config: RunnableConfig | None = (
            {
                "configurable": {
                    "thread_id": thread_id,
                    "checkpoint_ns": checkpoint_ns,
                    "checkpoint_id": parent_id,
                }
            }
            if parent_id
            else None
        )
        return CheckpointTuple(
            config={
                "configurable": {
                    "thread_id": thread_id,
                    "checkpoint_ns": checkpoint_ns,
                    "checkpoint_id": checkpoint_id,
                }
            },
            checkpoint=checkpoint,
            metadata=metadata,
            parent_config=parent_config,
            pending_writes=pending_writes,
        )

    def list(
        self,
        config: RunnableConfig | None,
        *,
        filter: dict[str, Any] | None = None,
        before: RunnableConfig | None = None,
        limit: int | None = None,
    ) -> Iterator[CheckpointTuple]:
        del filter, before
        if config is None:
            return
        configurable = config["configurable"]
        thread_id = str(configurable["thread_id"])
        checkpoint_ns = str(configurable.get("checkpoint_ns", ""))
        order_key = self._order_key(thread_id, checkpoint_ns)

        ids = self._redis.zrevrange(order_key, 0, (limit - 1) if limit else -1)
        for raw_id in ids:
            ckpt_id = raw_id.decode("utf-8") if isinstance(raw_id, bytes) else str(raw_id)
            tup = self.get_tuple(
                {
                    "configurable": {
                        "thread_id": thread_id,
                        "checkpoint_ns": checkpoint_ns,
                        "checkpoint_id": ckpt_id,
                    }
                }
            )
            if tup is not None:
                yield tup

    async def aget_tuple(self, config: RunnableConfig) -> CheckpointTuple | None:
        return self.get_tuple(config)

    async def aput(
        self,
        config: RunnableConfig,
        checkpoint: Checkpoint,
        metadata: CheckpointMetadata,
        new_versions: ChannelVersions,
    ) -> RunnableConfig:
        return self.put(config, checkpoint, metadata, new_versions)

    async def aput_writes(
        self,
        config: RunnableConfig,
        writes: Sequence[tuple[str, Any]],
        task_id: str,
        task_path: str = "",
    ) -> None:
        self.put_writes(config, writes, task_id, task_path)

    async def alist(
        self,
        config: RunnableConfig | None,
        *,
        filter: dict[str, Any] | None = None,
        before: RunnableConfig | None = None,
        limit: int | None = None,
    ) -> AsyncIterator[CheckpointTuple]:
        for item in self.list(config, filter=filter, before=before, limit=limit):
            yield item

    def clear_all_threads(self) -> int:
        """一键重置演示沙盒时，同步清理 Redis 中的演示会话断点。"""
        pattern = f"{self._prefix}:*"
        keys = list(self._redis.scan_iter(match=pattern, count=200))
        if not keys:
            return 0
        return int(self._redis.delete(*keys))


class RedisIpRateLimiter:
    """基于 Redis 的公网单 IP 限流器（固定 60 秒窗口计数）。"""

    def __init__(
        self,
        redis_client: redis.Redis,
        *,
        limit_per_minute: int = 10,
        key_prefix: str = "copilot:ratelimit",
    ) -> None:
        self._redis = redis_client
        self.limit_per_minute = limit_per_minute
        self._prefix = key_prefix

    def allow_request(self, client_ip: str) -> tuple[bool, int]:
        bucket = int(time.time() // 60)
        key = f"{self._prefix}:{client_ip}:{bucket}"
        count = int(self._redis.incr(key))
        if count == 1:
            self._redis.expire(key, 65)
        remaining = max(0, self.limit_per_minute - count)
        return count <= self.limit_per_minute, remaining
