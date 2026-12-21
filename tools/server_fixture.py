"""Small, explicit overrides for a disposable server's bundled configuration."""
from pathlib import Path
import re

BUNDLED = Path(__file__).resolve().parents[1] / "common/src/main/resources/assets/businesscraft/config"


def configure(text: str, settings: dict[str, str]) -> str:
    """The shipped settings with this fixture's values. A setting that no longer exists is an error."""
    left, section, out = dict(settings), "", []
    for line in text.splitlines():
        header = re.fullmatch(r"\s*\[([\w.]+)\]\s*", line)
        section = header[1] if header else section
        setting = re.match(r"(\s*)(\w+)\s*=", line)
        value = left.pop(f"{section}.{setting[2]}", None) if setting else None
        out.append(line if value is None else f"{setting[1]}{setting[2]} = {value}")
    if left:
        raise SystemExit(f"not in businesscraft.toml: {', '.join(left)}")
    return "\n".join(out) + "\n"
