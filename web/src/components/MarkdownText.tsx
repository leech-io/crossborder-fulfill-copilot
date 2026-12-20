import React from 'react';

interface MarkdownTextProps {
  text: string;
}

function renderInline(line: string, keyPrefix: string): React.ReactNode[] {
  // Tokenize **bold**, `code`, and [file.md · Pxx §x.x] citations safely as React nodes (zero dangerouslySetInnerHTML)
  const pattern = /(\*\*[^*]+\*\*|`[^`]+`|\[[^\]]+\.md\s*·\s*[^\]]+\])/g;
  const parts = line.split(pattern);

  return parts.map((part, idx) => {
    const key = `${keyPrefix}-${idx}`;
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return (
        <strong key={key} className="font-bold text-[#0f172a]">
          {part.slice(2, -2)}
        </strong>
      );
    }
    if (part.startsWith('`') && part.endsWith('`') && part.length > 2) {
      return (
        <code
          key={key}
          className="rounded bg-white/80 px-1 py-0.5 font-mono text-[11.5px] font-semibold text-[#1e40af]"
        >
          {part.slice(1, -1)}
        </code>
      );
    }
    if (part.startsWith('[') && part.endsWith(']') && part.includes('.md')) {
      return (
        <span
          key={key}
          className="mx-0.5 inline-block rounded bg-[#f5f3ff] px-1.5 py-0.5 font-mono text-[10.5px] font-semibold text-[#7c3aed]"
        >
          {part}
        </span>
      );
    }
    return <React.Fragment key={key}>{part}</React.Fragment>;
  });
}

/**
 * 轻量、零依赖、防 XSS 的 Markdown 渲染器：
 * 支持 ## 标题、**加粗**、`行内代码`、- 列表项、以及 [文件名 · 页码/条款] 紫标高亮。
 */
export function MarkdownText({ text }: MarkdownTextProps) {
  const lines = text.replace(/\r\n/g, '\n').split('\n');

  return (
    <div className="flex flex-col gap-1.5 text-[12.5px] leading-[20px] text-[#1e3a8a]">
      {lines.map((rawLine, idx) => {
        const line = rawLine.trim();
        if (!line) {
          return <div key={idx} className="h-0.5" />;
        }
        if (line.startsWith('### ')) {
          return (
            <h4 key={idx} className="mt-1 text-[12.5px] font-bold text-[#0f172a]">
              {renderInline(line.slice(4), `h3-${idx}`)}
            </h4>
          );
        }
        if (line.startsWith('## ')) {
          return (
            <h3 key={idx} className="mt-1 text-[13.5px] font-bold text-[#0f172a]">
              {renderInline(line.slice(3), `h2-${idx}`)}
            </h3>
          );
        }
        if (line.startsWith('- ') || line.startsWith('* ')) {
          return (
            <div key={idx} className="flex items-start gap-1.5 pl-1">
              <span className="mt-[7px] h-1.5 w-1.5 shrink-0 rounded-full bg-[#2563eb]" />
              <div className="min-w-0 flex-1">{renderInline(line.slice(2), `li-${idx}`)}</div>
            </div>
          );
        }
        return <p key={idx}>{renderInline(line, `p-${idx}`)}</p>;
      })}
    </div>
  );
}
