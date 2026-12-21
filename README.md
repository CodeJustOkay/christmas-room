# 圣诞空间奇境 · Christmas Room

一款圣诞主题的 PICO 空间应用（Android Spatial / Kotlin），参加 PICO × TRAE「圣诞空间奇境」Vibe Coding 空间作品征集赛。

## 作品简介

走进一间漂浮在真实房间里的雪夜圣诞客厅：

- **雪夜窗景**：深蓝夜空、月亮与星星，两扇透着夜色的窗
- **圣诞树**：三层圆锥树冠 + 树干，树顶金星持续旋转
- **会眨眼的彩球**：12 颗彩球自发光交替闪烁，像串灯一样呼吸
- **可拆开的礼物**：5 个系金色缎带的礼物盒，点击后盒盖飞起、金色光球升起
- **飘雪**：42 片雪花持续飘落，落到底部重新飘回空中

## 技术要点

- 纯程序化几何体搭建场景（`MeshResource.createBox/Sphere/Cone/Cylinder/Plane`），无外部模型依赖
- PICO Spatial SDK 6.3.4 + Jetpack Compose Spatial UI
- 交互：`CollisionComponent` + `InteractableComponent` + `detectSpatialTapGesture` 手势识别
- 材质注册表复用：同规格网格/材质只创建一次，避免重复分配
- 动画全部在 `SpatialView.update` 中以数据驱动更新，recompose 不会重建场景

## 构建

```bash
./gradlew assembleRelease
```

产物：`app/build/outputs/apk/release/app-release-unsigned.apk`（APK 由 Vibe Lab 平台统一签名）。

## 环境要求

- JDK 17
- Android SDK（platform-36 / build-tools 36）
- Gradle 8.13（wrapper 已提交）
