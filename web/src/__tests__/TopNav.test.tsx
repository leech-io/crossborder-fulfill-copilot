import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { TopNav } from '../components/TopNav';

describe('TopNav', () => {
  it('switches cleanly between the 3 real tabs and triggers reset callback', () => {
    const onTabChange = vi.fn();
    const onReset = vi.fn();

    render(
      <TopNav
        activeTab="workbench"
        onTabChange={onTabChange}
        onReset={onReset}
        resetting={false}
        fallbackActive={false}
        primaryModel="deepseek:deepseek-chat"
      />,
    );

    expect(screen.getByText('CrossBorder-Fulfill-Copilot')).toBeInTheDocument();
    expect(screen.getByText('主模型正常 · 自动降级就绪')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '库存补货与财务对账' }));
    expect(onTabChange).toHaveBeenCalledWith('inventory');

    fireEvent.click(screen.getByRole('button', { name: '安全护栏与 Eval 评测' }));
    expect(onTabChange).toHaveBeenCalledWith('security');

    fireEvent.click(screen.getByRole('button', { name: '重置演示数据' }));
    expect(onReset).toHaveBeenCalledTimes(1);
  });
});
