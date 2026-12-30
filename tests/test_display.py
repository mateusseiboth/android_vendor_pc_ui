"""Monitors run at their own refresh rate: no phone cap on how often Android draws."""

import unittest
import xml.etree.ElementTree as ET

import tree

FRAMEWORK = tree.REPO / "overlay/PcDesktopFrameworkOverlay"


class RefreshRateTest(unittest.TestCase):

    def test_render_rate_is_not_capped(self):
        values = {(kind, name): value for kind, name, value, _ in tree.read_overlay_values(FRAMEWORK)}
        self.assertEqual(values.get(("integer", "config_defaultRefreshRate")), "0")

    def test_small_chrome_updates_do_not_hold_the_top_rate(self):
        """#681: SurfaceFlinger's small area detection, as package:threshold (0 to 1)."""
        items = [
            item.text.strip()
            for xml in FRAMEWORK.glob("res/values/*.xml")
            for array in ET.parse(xml).getroot().iter("string-array")
            if array.get("name") == "config_smallAreaDetectionAllowlist"
            for item in array.iter("item")
        ]
        self.assertIn("com.android.chrome:0.05", items)
        for item in items:
            package, threshold = item.split(":")
            self.assertTrue(package and 0.0 < float(threshold) <= 1.0, item)


if __name__ == "__main__":
    unittest.main()
