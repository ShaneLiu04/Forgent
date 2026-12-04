"""生成 README 中的示意动画（GIF）。

这些动画按真实代码路径绘制，用来说明数据流向，不是运行录屏。
用法：python docs/assets/gen_demo_gifs.py   （需要 Pillow；Windows 自带微软雅黑，其他系统可用 --font 指定 CJK 字体）
"""
from __future__ import annotations

import argparse
import math
import pathlib
from dataclasses import dataclass, field

from PIL import Image, ImageDraw, ImageFont

W, H = 960, 540
BG = (11, 11, 13)
PANEL = (22, 22, 26)
BORDER = (46, 46, 52)
TEXT = (245, 245, 247)
MUTED = (152, 152, 160)
EMBER = (255, 122, 69)
TEAL = (57, 197, 187)
GREEN = (63, 185, 80)
AMBER = (210, 153, 34)
RED = (248, 81, 73)
PURPLE = (163, 113, 247)

FRAMES_PER_STEP = 14
FRAME_MS = 70
HOLD_FRAMES = 18

OUT_DIR = pathlib.Path(__file__).resolve().parent


def load_font(path: str | None, size: int, bold: bool = False) -> ImageFont.FreeTypeFont:
    candidates = [path] if path else []
    candidates += [
        r"C:\Windows\Fonts\msyhbd.ttc" if bold else r"C:\Windows\Fonts\msyh.ttc",
        "/System/Library/Fonts/PingFang.ttc",
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
    ]
    for c in candidates:
        if c and pathlib.Path(c).exists():
            return ImageFont.truetype(c, size)
    raise SystemExit("找不到 CJK 字体，请用 --font 指定")


@dataclass
class Node:
    key: str
    label: str
    sub: str
    x: int
    y: int
    w: int = 150
    h: int = 58
    color: tuple = EMBER

    @property
    def center(self):
        return self.x + self.w / 2, self.y + self.h / 2


@dataclass
class Step:
    active: list[str]
    caption: str
    edge: tuple[str, str] | None = None
    badge: str | None = None
    badge_color: tuple = GREEN


@dataclass
class Scene:
    name: str
    title: str
    subtitle: str
    nodes: list[Node]
    edges: list[tuple[str, str]]
    steps: list[Step]
    groups: list[tuple[str, tuple[int, int, int, int], tuple]] = field(default_factory=list)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def anchor(a: Node, b: Node):
    (ax, ay), (bx, by) = a.center, b.center
    dx, dy = bx - ax, by - ay
    if abs(dx) * a.h > abs(dy) * a.w:
        sx = a.x + (a.w if dx > 0 else 0)
        ex = b.x + (0 if dx > 0 else b.w)
        return (sx, ay), (ex, by)
    sy = a.y + (a.h if dy > 0 else 0)
    ey = b.y + (0 if dy > 0 else b.h)
    return (ax, sy), (bx, ey)


def arrow(d: ImageDraw.ImageDraw, p0, p1, color, width=2):
    d.line([p0, p1], fill=color, width=width)
    ang = math.atan2(p1[1] - p0[1], p1[0] - p0[0])
    size = 8
    left = (p1[0] - size * math.cos(ang - 0.45), p1[1] - size * math.sin(ang - 0.45))
    right = (p1[0] - size * math.cos(ang + 0.45), p1[1] - size * math.sin(ang + 0.45))
    d.polygon([p1, left, right], fill=color)


def ease(t):
    return 0.5 - 0.5 * math.cos(math.pi * t)


class Renderer:
    def __init__(self, font_path):
        self.f_title = load_font(font_path, 26, bold=True)
        self.f_sub = load_font(font_path, 15)
        self.f_node = load_font(font_path, 16, bold=True)
        self.f_small = load_font(font_path, 12)
        self.f_caption = load_font(font_path, 18)
        self.f_badge = load_font(font_path, 14, bold=True)

    def frame(self, scene: Scene, step_idx: int, t: float, done: set[str]):
        img = Image.new("RGB", (W, H), BG)
        d = ImageDraw.Draw(img)
        d.text((32, 22), scene.title, font=self.f_title, fill=TEXT)
        d.text((32, 58), scene.subtitle, font=self.f_sub, fill=MUTED)

        for label, (x0, y0, x1, y1), color in scene.groups:
            d.rounded_rectangle((x0, y0, x1, y1), radius=12, outline=mix(BG, color, 0.45), width=1)
            tw = d.textlength(label, font=self.f_small)
            d.rectangle((x0 + 12, y0 - 8, x0 + 20 + tw, y0 + 8), fill=BG)
            d.text((x0 + 16, y0), label, font=self.f_small, fill=mix(BG, color, 0.9), anchor="lm")

        nodes = {n.key: n for n in scene.nodes}
        step = scene.steps[step_idx]
        for a, b in scene.edges:
            p0, p1 = anchor(nodes[a], nodes[b])
            hot = step.edge == (a, b)
            arrow(d, p0, p1, mix(BORDER, TEXT, 0.35) if hot else BORDER, 2)

        pulse = 0.5 + 0.5 * math.sin(t * math.pi * 2)
        for n in scene.nodes:
            active = n.key in step.active
            fill = mix(PANEL, n.color, 0.22 + 0.12 * pulse) if active else (
                mix(PANEL, n.color, 0.10) if n.key in done else PANEL)
            outline = n.color if active else (mix(BORDER, n.color, 0.5) if n.key in done else BORDER)
            if active:
                d.rounded_rectangle((n.x - 4, n.y - 4, n.x + n.w + 4, n.y + n.h + 4), radius=12,
                                    outline=mix(BG, n.color, 0.35 + 0.3 * pulse), width=2)
            d.rounded_rectangle((n.x, n.y, n.x + n.w, n.y + n.h), radius=9, fill=fill, outline=outline, width=2)
            cx = n.x + n.w / 2
            d.text((cx, n.y + 19), n.label, font=self.f_node, fill=TEXT, anchor="mm")
            d.text((cx, n.y + 41), n.sub, font=self.f_small, fill=MUTED if not active else TEXT, anchor="mm")

        if step.edge:
            p0, p1 = anchor(nodes[step.edge[0]], nodes[step.edge[1]])
            e = ease(min(1.0, t * 1.25))
            px, py = p0[0] + (p1[0] - p0[0]) * e, p0[1] + (p1[1] - p0[1]) * e
            color = nodes[step.edge[1]].color
            d.ellipse((px - 9, py - 9, px + 9, py + 9), fill=mix(BG, color, 0.35))
            d.ellipse((px - 5, py - 5, px + 5, py + 5), fill=color)

        if step.badge:
            n = nodes[step.active[-1]] if step.active else None
            if n:
                bw = d.textlength(step.badge, font=self.f_badge) + 18
                bx, by = n.x + n.w - bw + 6, n.y - 14
                d.rounded_rectangle((bx, by, bx + bw, by + 22), radius=11, fill=step.badge_color)
                d.text((bx + bw / 2, by + 11), step.badge, font=self.f_badge, fill=BG, anchor="mm")

        d.rounded_rectangle((32, H - 92, W - 32, H - 44), radius=10, fill=PANEL, outline=BORDER)
        idx = f"{step_idx + 1}/{len(scene.steps)}"
        d.text((50, H - 68), idx, font=self.f_badge, fill=TEAL, anchor="lm")
        shown = step.caption[: max(1, int(len(step.caption) * min(1.0, t * 1.6)))]
        d.text((100, H - 68), shown, font=self.f_caption, fill=TEXT, anchor="lm")

        d.text((32, H - 22), "示意动画 · 按真实代码路径绘制，非运行录屏", font=self.f_small, fill=MUTED, anchor="lm")
        d.text((W - 32, H - 22), "Forgent", font=self.f_small, fill=MUTED, anchor="rm")
        return img

    def render(self, scene: Scene):
        frames = []
        done: set[str] = set()
        for i, step in enumerate(scene.steps):
            for f in range(FRAMES_PER_STEP):
                frames.append(self.frame(scene, i, f / (FRAMES_PER_STEP - 1), done))
            done.update(step.active)
        last = self.frame(scene, len(scene.steps) - 1, 1.0, done)
        frames.extend([last] * HOLD_FRAMES)
        palette_src = frames[len(frames) // 2].quantize(colors=128, method=Image.Quantize.MEDIANCUT)
        quantized = [fr.quantize(palette=palette_src, dither=Image.Dither.NONE) for fr in frames]
        out = OUT_DIR / f"{scene.name}.gif"
        quantized[0].save(out, save_all=True, append_images=quantized[1:], duration=FRAME_MS,
                          loop=0, optimize=True, disposal=1)
        return out


def scene_architecture() -> Scene:
    n = [
        Node("ui", "Vue 3 前端", "Web / Electron", 40, 110, color=TEAL),
        Node("nginx", "Nginx", "唯一对外端口 80", 40, 230, color=TEAL),
        Node("sec", "安全过滤链", "JWT Cookie / API Key", 250, 230, color=AMBER),
        Node("tenant", "租户上下文", "TenantContext", 250, 350, color=AMBER),
        Node("craft", "CraftEngine", "OTAC 任务编排", 460, 110, color=EMBER),
        Node("rag", "RagPipeline", "混合检索问答", 460, 230, color=EMBER),
        Node("swarm", "Swarm", "多角色并行执行", 460, 350, color=EMBER),
        Node("mysql", "MySQL", "业务 + BM25", 680, 110, w=120, color=PURPLE),
        Node("milvus", "Milvus", "向量检索", 815, 110, w=125, color=PURPLE),
        Node("redis", "Redis", "缓存 / 吊销表", 680, 230, w=120, color=PURPLE),
        Node("py", "Python AI", "gRPC Embed/OCR", 815, 230, w=125, color=GREEN),
        Node("llm", "LLM", "百炼 / Ollama", 680, 350, w=120, color=GREEN),
        Node("obs", "Prometheus", "带 Token 抓取", 815, 350, w=125, color=RED),
    ]
    edges = [("ui", "nginx"), ("nginx", "sec"), ("sec", "tenant"), ("sec", "rag"), ("rag", "craft"),
             ("rag", "swarm"), ("craft", "mysql"), ("rag", "redis"), ("redis", "py"), ("swarm", "llm"),
             ("mysql", "milvus"), ("llm", "obs")]
    steps = [
        Step(["ui"], "用户在 Web 或桌面端发起提问"),
        Step(["nginx"], "Nginx 是唯一对外端口，其余基础设施只绑定 127.0.0.1", ("ui", "nginx")),
        Step(["sec"], "安全过滤链：HttpOnly Cookie 中的 JWT（含 jti 吊销检查）或 API Key", ("nginx", "sec")),
        Step(["tenant"], "解析出用户与租户，写入 TenantContext，异步任务也会传递", ("sec", "tenant")),
        Step(["rag"], "RagPipeline 处理知识问答：缓存 → 改写 → 三路召回 → 重排", ("sec", "rag")),
        Step(["redis"], "答案缓存按 租户+用户+知识库 隔离，知识库更新即失效", ("rag", "redis")),
        Step(["py"], "向量化 / OCR / 重排走 gRPC，Java 与 Python 共用同一份 proto", ("redis", "py")),
        Step(["craft"], "复杂目标交给 CraftEngine：规划、执行、审查循环", ("rag", "craft")),
        Step(["mysql", "milvus"], "检索数据：MySQL 全文 + BM25，Milvus 向量", ("craft", "mysql")),
        Step(["swarm"], "Swarm 按依赖层并行执行步骤，统计真实 token 用量", ("rag", "swarm")),
        Step(["llm"], "模型调用带熔断与降级，降级结果会被识别、不会被当作成功", ("swarm", "llm")),
        Step(["obs"], "指标端点需 Bearer Token，告警 Webhook 同样鉴权", ("llm", "obs")),
    ]
    groups = [("接入层", (28, 96, 214, 300), TEAL), ("安全", (238, 216, 414, 420), AMBER),
              ("编排层", (448, 96, 624, 420), EMBER), ("数据与模型", (668, 96, 950, 420), PURPLE)]
    return Scene("architecture", "系统架构与请求链路", "从浏览器到模型：每一跳都经过鉴权、隔离与可观测", n, edges, steps, groups)


def scene_rag() -> Scene:
    n = [
        Node("q", "用户问题", "kbIds 可选", 40, 175, color=TEAL),
        Node("cache", "范围缓存", "租户+用户+知识库", 40, 290, color=AMBER),
        Node("rw", "Query 改写", "简单问题跳过", 240, 175, color=EMBER),
        Node("vec", "向量召回", "Milvus · VarChar 主键", 440, 95, w=170, color=PURPLE),
        Node("bm25", "BM25 召回", "MySQL · 保留词频", 440, 175, w=170, color=PURPLE),
        Node("graph", "图谱召回", "Neo4j · 可选", 440, 255, w=170, color=PURPLE),
        Node("rrf", "RRF 融合", "知识库+全文哈希去重", 680, 175, w=180, color=EMBER),
        Node("rerank", "Cross-Encoder", "精排 Top-K", 680, 290, w=180, color=EMBER),
        Node("llm", "LLM 生成", "流式 · [编号] 引用", 440, 365, w=170, color=GREEN),
        Node("save", "写回缓存", "知识库变更即失效", 240, 365, color=AMBER),
    ]
    edges = [("q", "cache"), ("q", "rw"), ("rw", "vec"), ("rw", "bm25"), ("rw", "graph"), ("vec", "rrf"),
             ("bm25", "rrf"), ("graph", "rrf"), ("rrf", "rerank"), ("rerank", "llm"), ("llm", "save")]
    steps = [
        Step(["q"], "用户提问，可限定知识库范围"),
        Step(["cache"], "先查缓存：键包含租户、用户与排序后的知识库 ID，杜绝跨用户串答", ("q", "cache"),
             badge="MISS", badge_color=AMBER),
        Step(["rw"], "复杂度判断：简单问题直接检索，复杂问题先改写", ("q", "rw")),
        Step(["vec"], "向量召回：按字符串主键回填 chunk ID", ("rw", "vec")),
        Step(["bm25"], "BM25 召回：分词保留重复词，词频真实参与打分", ("rw", "bm25")),
        Step(["graph"], "图谱召回（可选）：实体关系补充上下文", ("rw", "graph")),
        Step(["rrf"], "RRF 融合：以 知识库+规范化全文 SHA-256 去重，不再按前 50 字合并", ("bm25", "rrf")),
        Step(["rerank"], "Cross-Encoder 精排，保留最相关的片段", ("rrf", "rerank")),
        Step(["llm"], "按编号拼装资料，模型流式生成并用 [编号] 标注出处", ("rerank", "llm")),
        Step(["save"], "高频问题写回缓存；上传/回滚/删除知识库时事件驱动失效", ("llm", "save"),
             badge="CACHED", badge_color=GREEN),
    ]
    groups = [("三路召回", (428, 85, 622, 323), PURPLE)]
    return Scene("rag-pipeline", "混合检索 RAG 流水线", "向量 + BM25 + 图谱三路召回，RRF 融合后精排生成", n, edges, steps, groups)


def scene_otac() -> Scene:
    n = [
        Node("goal", "复杂目标", "如：写一份调研报告", 40, 95, color=TEAL),
        Node("observe", "Observe", "理解目标与预算", 260, 90, color=EMBER),
        Node("think", "Think", "LLM 规划 → DAG 校验", 500, 90, w=170, color=EMBER),
        Node("human", "人工确认", "高风险计划暂停", 740, 90, w=170, color=AMBER),
        Node("act", "Act", "Swarm 分层并行", 500, 230, w=170, color=EMBER),
        Node("check", "Check", "Reviewer + LoopEngine", 260, 230, w=170, color=PURPLE),
        Node("replan", "REPLAN", "带审查意见重规划", 40, 345, w=170, color=AMBER),
        Node("done", "完成", "或轮次/预算耗尽中止", 740, 345, w=170, color=GREEN),
    ]
    edges = [("goal", "observe"), ("observe", "think"), ("think", "human"), ("human", "act"), ("think", "act"),
             ("act", "check"), ("check", "replan"), ("replan", "observe"), ("check", "done")]
    steps = [
        Step(["goal"], "用户提交一个需要多步完成的目标"),
        Step(["observe"], "Observe：识别任务类型，估算 token 与时间预算", ("goal", "observe")),
        Step(["think"], "Think：LLM 产出计划，校验步骤数、依赖存在、无环；失败回退模板", ("observe", "think"),
             badge="DAG OK", badge_color=GREEN),
        Step(["human"], "高风险计划暂停，等待用户回复“确认”或修改意见", ("think", "human"),
             badge="PAUSED", badge_color=AMBER),
        Step(["act"], "Act：同一依赖层的步骤并行执行，模型与租户上下文随任务传递", ("human", "act")),
        Step(["check"], "Check：Reviewer 打分，预算/反思/结构检查依次评估", ("act", "check")),
        Step(["replan"], "未通过：审查意见注入下一轮规划，而不是原样重试", ("check", "replan"),
             badge="REPLAN", badge_color=AMBER),
        Step(["observe", "think"], "第二轮：计划吸收反馈后重新生成", ("replan", "observe")),
        Step(["act", "check"], "再次执行与审查", ("think", "act")),
        Step(["done"], "通过则交付；轮次或预算耗尽则明确中止，不会伪装成功", ("check", "done"),
             badge="PASS", badge_color=GREEN),
    ]
    return Scene("otac-loop", "OTAC 目标驱动循环", "Observe → Think → Act → Check，审查不通过时带反馈重规划", n, edges, steps)


def scene_security() -> Scene:
    n = [
        Node("req", "外部请求", "浏览器 / 脚本 / Agent", 40, 145, w=170, color=TEAL),
        Node("jwt", "JWT 过滤器", "HttpOnly Cookie · jti", 260, 100, w=170, color=AMBER),
        Node("key", "API Key 过滤器", "SCOPE_* 权限", 260, 190, w=170, color=AMBER),
        Node("guard", "GuardRail", "注入 / PII 检测", 480, 145, w=170, color=PURPLE),
        Node("ssrf", "出站 URL 校验", "逐跳校验重定向", 480, 275, w=170, color=RED),
        Node("ext", "外部网站", "仅公网地址", 720, 275, w=170, color=GREEN),
        Node("cb", "OpenClaw 回调", "HMAC + 300s 窗口", 40, 355, w=170, color=AMBER),
        Node("plugin", "插件上传", "SHA-256 白名单", 260, 355, w=170, color=RED),
        Node("ok", "业务处理", "用户/租户已确定", 720, 145, w=170, color=EMBER),
    ]
    edges = [("req", "jwt"), ("req", "key"), ("jwt", "guard"), ("key", "guard"), ("guard", "ok"),
             ("guard", "ssrf"), ("ssrf", "ext"), ("cb", "plugin")]
    steps = [
        Step(["req"], "请求进入：系统没有任何默认账号，管理员首次启动时生成"),
        Step(["jwt"], "JWT 只放在 HttpOnly Cookie；登出写入 jti 吊销表", ("req", "jwt")),
        Step(["key"], "API Key 映射到真实用户，并授予 SCOPE_* 细粒度权限", ("req", "key")),
        Step(["guard"], "GuardRail：完整攻击短语才判定注入，手机号/身份证带数字边界", ("jwt", "guard")),
        Step(["ok"], "通过后进入业务逻辑，记忆与工具只使用服务端确定的用户 ID", ("guard", "ok"),
             badge="200", badge_color=GREEN),
        Step(["ssrf"], "抓取网页前解析 DNS：拒绝内网、回环、元数据地址，重定向逐跳复检", ("guard", "ssrf"),
             badge="169.254.* 拒绝", badge_color=RED),
        Step(["ext"], "只有全部解析结果都是公网地址才会真正发起请求", ("ssrf", "ext")),
        Step(["cb"], "外部 Agent 回调：HMAC-SHA256 签名 + 时间戳窗口，常量时间比较"),
        Step(["plugin"], "插件默认关闭；开启后只加载 SHA-256 在白名单内的 JAR", ("cb", "plugin"),
             badge="DENY", badge_color=RED),
    ]
    return Scene("security-flow", "安全纵深", "鉴权、输入护栏、出站防 SSRF、回调签名与插件白名单", n, edges, steps)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--font", help="CJK 字体路径（默认自动查找）")
    args = ap.parse_args()
    r = Renderer(args.font)
    for scene in (scene_architecture(), scene_rag(), scene_otac(), scene_security()):
        out = r.render(scene)
        print(f"{out.name}: {out.stat().st_size / 1024:.0f} KB")


if __name__ == "__main__":
    main()
