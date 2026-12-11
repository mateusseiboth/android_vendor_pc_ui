"""The image editor (share sheet "Edit") and DocumentsUI's quick viewer depend on the edition: PcViewer on
microG, Google's Viewer on the Google apps edition. The device tree's editions/ overlays set them, switched by
/system_ext/overlay/config/config.xml; an overlay here would win over both (product is above system)."""

import unittest

import tree

EDITION_VALUES = [
    ("android", "config_preferredSystemImageEditor"),
    ("android", "config_systemImageEditor"),
    ("com.android.documentsui", "trusted_quick_viewer_package"),
]


def find_value(target, name):
    for overlay_dir, overlay_target in tree.find_overlays():
        if overlay_target != target:
            continue
        for _, value_name, text, _ in tree.read_overlay_values(overlay_dir):
            if value_name == name:
                return text
    return None


@unittest.skipUnless(tree.has_tree(), "needs the Android source tree (ANDROID_BUILD_TOP)")
class ViewerTest(unittest.TestCase):

    def test_edition_values_are_left_to_the_device_tree(self):
        for target, name in EDITION_VALUES:
            with self.subTest(resource=name):
                self.assertIsNone(find_value(target, name))


if __name__ == "__main__":
    unittest.main()
