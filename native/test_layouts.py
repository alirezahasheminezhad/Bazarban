"""ویجت اندروید فقط چند نوع View را می‌پذیرد؛ مورد دیگر فقط روی گوشی و با «خطا در بارگیری ویجت» دیده می‌شود."""
import pathlib
import xml.etree.ElementTree as ET

ALLOWED = {"LinearLayout", "TextView", "ImageView", "FrameLayout", "RelativeLayout"}
for f in (pathlib.Path(__file__).parent / "res/layout").glob("*.xml"):
    bad = {e.tag for e in ET.parse(f).iter()} - ALLOWED
    assert not bad, f"{f.name}: {bad}"
print("layouts ok")
