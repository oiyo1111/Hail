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
    if txt.count("{") != txt.count("}") or txt.count("(") != txt.count(")"):
        errs.append(f"Brace Err: {os.path.basename(f)}")
    body = "".join(l for l in lines if not l.startswith(("import ", "package ")))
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
