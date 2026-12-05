# Common device tree for Samsung Exynos7885 devices

# Device List
- Galaxy A10 (exynos7884B)
- Galaxy A20 (exynos7884B)
- Galaxy A20e (exynos7884B)
- Galaxy A30 (exynos7904)
- Galaxy A30s (exynos7904)
- Galaxy A40 (exynos7904)

# Why exynos7885? isn't that another SoC made by Samsung?
- Yes it is, exynos7884B and exynos7904 are 2nd and 3rd revisions of exynos7885 with lower CPU and GPU clockspeed and have newer Mali GPU drivers
- We restored the original clock and voltage tables of exynos7885 to these phones.

# YAAP fifteen
- Branch `yaap-fifteen` of the common, device and vendor trees (and of the slsi sepolicy): everything from the LineageOS 22.2 build, on YAAP (Android 15). YAAP has no Lineage SDK, so ExynosParts runs charging control itself.
- Sync YAAP fifteen, add `manifests/exynos7885.xml` to `.repo/local_manifests/`, then from the top of the tree:
  - `bash device/samsung/exynos7885-common/patches/apply-patches.sh`
  - `. build/envsetup.sh && lunch yaap_<a10|a20|a20e|a30|a30s|a40>-userdebug && m yaap`

```
#
# SPDX-FileCopyrightText: 2025 The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#
```
