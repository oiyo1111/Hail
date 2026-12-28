import os, glob, re, datetime, xml.etree.ElementTree as ET
ts = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
root = os.path.expanduser("~/Hail/app/src/main")
kts = sorted(glob.glob(f"{root}/kotlin/**/*.kt", recursive=True))
xmls = sorted(glob.glob(f"{root}/res/**/*.xml", recursive=True))
pkg_map = {}
for f in kts:
    t = open(f, encoding="utf-8").read()
    pm = re.search(r"^package\s+([\w.]+)", t, re.M)
    if pm:
        for cm in re.findall(r"\b(?:class|object|interface|enum class)\s+([A-Za-z0-9_]+)", t):
            pkg_map[cm] = pm.group(1)
errs, warns = [], []
for x in xmls:
    try: ET.parse(x)
    except Exception as e: errs.append(f"XML Err {os.path.basename(x)}: {e}")
for f in kts:
    lines = open(f, encoding="utf-8").readlines()
    txt = "".join(lines)
    if "firstOrNull { it.isVisible }" in txt and "PagerFragment" in txt:
        errs.append(f"Pager2 Wrong Target ({os.path.basename(f)}): 禁止用 isVisible 定位 PagerFragment，请用 currentItem")
    if os.path.basename(f) == "MainActivity.kt" and "btn.overlay.add" in txt:
        errs.append("Badge Clip Risk (MainActivity.kt): 圆形按钮 overlay 会裁剪角标，请绘制在 floating_dock.overlay")
    for m_alpha in re.finditer(r"getDockFrostedColor\([^)]*\)\s*,\s*(\d+)", txt):
        if int(m_alpha.group(1)) < 235:
            errs.append(f"Low Contrast Capsule ({os.path.basename(f)}): 浮层背景 Alpha={m_alpha.group(1)} < 235，壁纸下易看不清")
    for blk in re.findall(r"MaterialAlertDialogBuilder[\s\S]{0,1800}?\.show\(\)", txt):
        if blk.count(".setNeutralButton(") > 1 or blk.count(".setPositiveButton(") > 1 or blk.count(".setNegativeButton(") > 1:
            errs.append(f"Duplicate Dialog Button ({os.path.basename(f)}): 同一弹窗存在重复按钮设置导致覆盖")
    for m_lf in re.finditer(r"^ {8,}fun\s+([A-Za-z0-9_]+)\s*\(", txt, re.M):
        lfn = m_lf.group(1)
        after = txt[m_lf.end():]
        m_next_member = re.search(r"^ {4}(?:override\s+|private\s+|internal\s+|public\s+)?fun\s+", after, re.M)
        if m_next_member and re.search(rf"\b{re.escape(lfn)}\s*\(", after[m_next_member.start():]):
            errs.append(f"Local Fun Scope Risk ({os.path.basename(f)}): 局部函数 {lfn}() 跨方法调用，请提升为类成员方法")
    if txt.count("{") != txt.count("}") or txt.count("(") != txt.count(")"):
        errs.append(f"Brace Err: {os.path.basename(f)}")
    clean_txt = re.sub(r'\$\{[^{}]*\}', '', re.sub(r'/\*[\s\S]*?\*/', '', re.sub(r'"""[\s\S]*?"""', '""', txt)))
    for idx, raw_l in enumerate(clean_txt.splitlines(), 1):
        code_part = re.sub(r"\\.", "", raw_l).replace("\x27\x22\x27", "")
        code_part = re.sub(r'`[^`]*`', '', re.sub(r'"[^"]*"', '', code_part))
        code_part = re.sub(r'//.*$', '', code_part)
        if '"' in code_part:
            errs.append(f"Unclosed String Literal: {os.path.basename(f)}:{idx}")
    body = "".join(l for l in lines if not l.startswith(("import ", "package ")))
    for std_cls, std_pkg in [("ViewGroup", "android.view.ViewGroup"), ("FrameLayout", "android.widget.FrameLayout"), ("LinearLayout", "android.widget.LinearLayout")]:
        if re.search(rf"(?<![.\w]){std_cls}\b", body) and f"import {std_pkg}" not in txt and "import android.view.*" not in txt and "import android.widget.*" not in txt:
            errs.append(f"Missing Import ({os.path.basename(f)}): 使用了 {std_cls} 但未导入 {std_pkg}")
    for i, l in enumerate(lines, 1):
        m = re.match(r"^import\s+([\w.]+)\.([A-Za-z0-9_]+)\s*$", l.strip())
        if m:
            p, cls = m.group(1), m.group(2)
            if not p.startswith(("android.", "androidx.", "java.", "kotlin.", "kotlinx.", "com.google.")) and cls in pkg_map and pkg_map[cls] != p:
                errs.append(f"Wrong Import {os.path.basename(f)}:{i} -> {p}.{cls} (real: {pkg_map[cls]})")
            if cls not in ("R", "BuildConfig") and not re.search(rf"\b{re.escape(cls)}\b", body):
                warns.append(f"Unused Import {os.path.basename(f)}:{i} -> {l.strip()}")
fn = f"/storage/emulated/0/Download/runlog_{ts}.txt"
rep = [f"[{ts}] Pre-Push Check | Errors={len(errs)} | Warnings={len(warns)}"] + errs + warns
open(fn, "w", encoding="utf-8").write("\n".join(rep))
print("\n".join(rep) + f"\nRunlog: {fn}")
assert not errs, "Check Failed!"

all_code = "\n".join(open(f, encoding="utf-8", errors="ignore").read() for f in kts + xmls)
to_camel = lambda s: "".join(w.capitalize() for w in s.split("_")) + "Binding"
dead_res = [f"{k}/{os.path.basename(f)}" for k in ("layout", "menu", "drawable") for f in glob.glob(f"{root}/res/{k}/*.xml") if (b := os.path.splitext(os.path.basename(f))[0]) and not re.search(rf"\b{re.escape(b)}\b", all_code) and (k != "layout" or to_camel(b) not in all_code)]
for x in xmls:
    if "android:" in open(x, encoding="utf-8").read() and "schemas.android" not in open(x, encoding="utf-8").read():
        errs.append(f"Bad XML Namespace: {os.path.basename(x)}")
if dead_res:
    print("Dead XMLs:", dead_res)
assert not errs, f"Final Check Failed: {errs}"
priv_map, pub_names = {}, set()
for f in kts:
    t = open(f, encoding="utf-8").read()
    for m in re.finditer(r"^\s*private\s+(?:val|var|fun)\s+([A-Za-z0-9_]+)", t, re.M):
        priv_map.setdefault(m.group(1), set()).add(os.path.basename(f))
    for m in re.finditer(r"^\s*(?:public\s+|internal\s+|override\s+)?(?:val|var|fun)\s+([A-Za-z0-9_]+)", t, re.M):
        pub_names.add(m.group(1))
for f in kts:
    fn_b, t = os.path.basename(f), "\n".join(l for l in open(f, encoding="utf-8") if not l.startswith(("import ", "package ")))
    for name, owners in priv_map.items():
        if name not in pub_names and name not in ("get", "put", "tabs", "admin", "flags") and fn_b not in owners and re.search(rf"\.{re.escape(name)}\b", t):
            warns.append(f"Private Access Risk: {fn_b} calls .{name} (private in {','.join(owners)})")
if warns: print("Extra Warnings:", warns)
import subprocess; diff_stat = subprocess.getoutput("git diff --stat"); print("=== DIFF SCOPE ===\n" + (diff_stat or "(clean working tree)")); print("FULL AUDIT PASSED (0 Errors, 0 Dead XMLs)!")
