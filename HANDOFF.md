# 《冰镇 Hail》项目新会话对接规范（最新基准）

## 1. 新会话协作铁律
- **只读优先**：修改代码前必须先用只读命令核查目标文件真实上下文，严禁盲改与脱离架构臆断。
- **绕开 `/tmp` 限制**：所有命令日志统一重定向至 `/sdcard/Download/runlog_*.txt`，排查完毕后及时清理，严禁污染工作区。
- **命令精简防截断**：Python 写入脚本必须使用单引号 `<< 'EOF'` 防吞 Kotlin 的 `$` 符号；超长代码块必须拆分为多段短命令执行，避免手机终端粘贴截断。
- **推送前标准门禁**：每次推送前必跑 `rm -f /sdcard/Download/runlog_*.txt /sdcard/Download/term_log_*.txt && python3 ~/Hail/prepush_check.py`，确保 `Errors=0 | Warnings=0` 后再执行 `git add -A && git commit -m "<规范描述>" && git push && ghbuild`。

## 2. 核心架构与最新状态（已落地）
- **环境路径**：本地源码 `~/Hail`（Termux），推送至 GitHub 触发云端构建（本地无完整 Android SDK）。
- **全站统一弹窗 (`ActionSheet.kt`)**：所有 `showList` 均渲染为圆角分组卡片（`colorSurfaceContainerHigh`），选中项（`●`/`✓`）主色高亮，危险操作（移出/卸载/冻回/隐藏标签）自动隔离为底部红色预警卡片。
- **首页单选长按菜单 (`PagerFragment.kt`)**：取消旧版「更多操作 ▸」二级跳板，单层集成：
  - 临时运行态顶部续期卡（`+15分钟` / `立即冻回` / `转为常驻`）
  - 顶部双胶囊（`启动` + `解冻/冻结`）
  - 统一手风琴卡片（主按钮 `临时启用 · 熄屏冻回` + 右侧 `定时冻回 ▾` 展开 15/30/60 分钟/自定义及定时任务）
  - 2×3 整理工具宫格（置顶、标签分组、白名单、创建快捷方式、应用信息、复制包名）
  - 底部危险操作双胶囊（`移出首页` / `解冻并移出`）
- **应用探查长按菜单 (`AppsFragment.kt`)**：顶部 `纳管并立即冻结` + `加入分组 ▾` 就地展开胶囊、工具双列矩阵与底部危险卸载区。
- **文案与使用指导 (`strings.xml` / `SettingsFragment.kt`)**：全站文案已按“信、雅、达”精简统一，内置《功能速查与使用指导》已同步最新交互。

## 3. 常用只读排查模板
```bash
python3 - << 'PY' > /sdcard/Download/runlog_check.txt 2>&1
import os
p = os.path.expanduser('~/Hail/app/src/main/kotlin/com/aistra/hail/ui/home/PagerFragment.kt')
for i, l in enumerate(open(p, encoding='utf-8'), 1):
    if '关键词' in l: print(f'{i}: {l.rstrip()}')
PY
cat /sdcard/Download/runlog_check.txt
```
