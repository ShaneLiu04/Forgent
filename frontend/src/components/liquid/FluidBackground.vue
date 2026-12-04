<template>
  <div class="ambient" aria-hidden="true">
    <div class="ambient__glow"></div>
    <div class="ambient__grid"></div>
  </div>
</template>

<style scoped>
/* 安静的环境光：一束来自顶部的余烬色微光 + 极淡网格，不抢内容 */
.ambient {
  position: fixed;
  inset: 0;
  /* 依赖 .app-root 的 isolation 形成层叠上下文：负层级让它位于页面背景之上、所有内容之下 */
  z-index: -1;
  pointer-events: none;
  overflow: hidden;
  background: var(--bg-void);
}

.ambient__glow {
  position: absolute;
  left: 50%;
  top: -38vh;
  width: 120vw;
  height: 70vh;
  transform: translateX(-50%);
  background: radial-gradient(
    closest-side,
    color-mix(in srgb, var(--accent) 14%, transparent),
    color-mix(in srgb, var(--accent) 4%, transparent) 55%,
    transparent
  );
  filter: blur(20px);
}

.ambient__grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(var(--hairline) 1px, transparent 1px),
    linear-gradient(90deg, var(--hairline) 1px, transparent 1px);
  background-size: 56px 56px;
  mask-image: radial-gradient(ellipse 70% 55% at 50% 0%, #000 0%, transparent 75%);
  -webkit-mask-image: radial-gradient(ellipse 70% 55% at 50% 0%, #000 0%, transparent 75%);
  opacity: 0.55;
}
</style>
