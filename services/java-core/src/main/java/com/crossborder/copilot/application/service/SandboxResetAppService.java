package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.SandboxDtos.ResetResult;

/**
 * DDD 应用层接口 · 演示沙盒数据一键还原用例。
 */
public interface SandboxResetAppService {

    ResetResult resetSandboxData();
}
