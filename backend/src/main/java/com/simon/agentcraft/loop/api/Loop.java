package com.simon.agentcraft.loop.api;

/**
 * Loop 迭代接口
 *
 * <p>所有迭代循环组件（OTAC、Reviewer、Reflection、Budget 等）均需实现此接口。</p>
 */
public interface Loop {

    /**
     * Loop 名称
     */
    String name();

    /**
     * 执行一次循环判定
     *
     * @param context 循环上下文
     * @return 循环结果
     */
    LoopOutcome evaluate(LoopContext context);
}
