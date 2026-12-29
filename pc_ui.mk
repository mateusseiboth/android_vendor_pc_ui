# Desktop UI of LineageOS for PCs: Googlebook-like desktop windowing, taskbar, status bar and
# window headers. Inherit from the device's product makefile:
#   $(call inherit-product, vendor/pc/ui/pc_ui.mk)

PC_UI_DIR := vendor/pc/ui

# Runtime resource overlays (overlay/).
PRODUCT_PACKAGES += \
    PcDesktopFrameworkOverlay \
    PcDesktopLauncherOverlay \
    PcDesktopSettingsOverlay \
    PcDesktopSettingsProviderOverlay \
    PcDesktopSystemUIOverlay

# Built-in wallpapers from Unsplash, with the photographer shown in the picker (wallpapers/).
PRODUCT_PACKAGES += \
    PcWallpapers

# Default wallpaper (default-wallpaper/, credits in wallpapers/CREDITS). WallpaperManager reads
# ro.config.wallpaper before the framework's default_wallpaper resource, so no density variants are needed.
PRODUCT_COPY_FILES += \
    $(PC_UI_DIR)/default-wallpaper/default_wallpaper.jpg:$(TARGET_COPY_OUT_PRODUCT)/media/wallpaper/default_wallpaper.jpg
PRODUCT_PRODUCT_PROPERTIES += \
    ro.config.wallpaper=/product/media/wallpaper/default_wallpaper.jpg

# Runtime permissions granted by default (the status bar calendar reads the calendar).
PRODUCT_COPY_FILES += \
    $(PC_UI_DIR)/permissions/default-permissions-pc-ui.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/default-permissions/default-permissions-pc-ui.xml

# Lock screen clock styles for the style picker (packages/apps/PcClocks).
$(call inherit-product-if-exists, packages/apps/PcClocks/pc_clocks.mk)

# The screensaver, a clock and the person's photos, and its overlay that makes it the default (packages/apps/PcScreensaver).
$(call inherit-product-if-exists, packages/apps/PcScreensaver/pc_screensaver.mk)

# aconfig values that Googlebook ships enabled, added to the cp2a release config (flags/).
PRODUCT_RELEASE_CONFIG_MAPS += $(PC_UI_DIR)/flags/release_config_map.textproto

# Window extensions (activity embedding for all apps) and Settings' large screen layout come
# from build/make/target/product/large_screen_common.mk, which vendor/lineage/config/tablet.mk
# already inherits.
