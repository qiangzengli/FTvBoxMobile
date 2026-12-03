"""Verify that phone and television layouts retain the expected view IDs and types."""
from pathlib import Path
import json
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def ids(path):
    return {
        element.attrib[ANDROID + "id"].split("/")[-1]: element.tag
        for element in ET.parse(path).getroot().iter()
        if ANDROID + "id" in element.attrib
    }


# The single-Activity host mounts PlaybackSection directly, without a Fragment container.
screen_container_types = {("activity_detail.xml", "previewPlayer"): "FrameLayout"}
baseline = json.loads((ROOT / "tools/reference_layout_contracts.json").read_text())["layouts"]
for filename, original_ids in baseline.items():
    for variant in ("layout", "layout-port", "layout-television"):
        path = RES / variant / filename
        if not path.exists():
            path = RES / "layout" / filename
        assert path.exists(), f"Missing layout: {path}"
        actual_ids = ids(path)
        for name, view_type in original_ids.items():
            # The episode dialog sizes its list without the upstream half-screen guide.
            if (filename, name) == ("dialog_episode.xml", "episode_half"):
                assert name not in actual_ids, (variant, filename, name)
                continue
            expected_type = screen_container_types.get((filename, name), view_type)
            assert actual_ids.get(name) == expected_type, (
                variant, filename, name, expected_type, actual_ids.get(name)
            )

tv_overrides = sorted((RES / "layout-television").glob("*.xml"))
for path in tv_overrides:
    tv_ids = ids(path)
    for name, view_type in ids(RES / "layout" / path.name).items():
        assert tv_ids.get(name) == view_type, (
            "layout-television", path.name, name, view_type, tv_ids.get(name)
        )
print(f"Verified {len(baseline)} reference layouts and {len(tv_overrides)} television overrides.")
