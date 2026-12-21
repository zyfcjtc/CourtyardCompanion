# 第三方组件与许可

庭院小助手的项目许可适用于自有代码。下列组件、模型和素材保留各自的版权和许可。界面和构建工具版本见 [build.gradle](https://github.com/zyfcjtc/CourtyardCompanion/blob/main/build.gradle)。识图与 Shizuku 依赖的版本及 SHA-256 校验值见 [scripts/prepare.py](https://github.com/zyfcjtc/CourtyardCompanion/blob/main/scripts/prepare.py)。

| 组件 | 用途 | 许可及上游来源 |
| --- | --- | --- |
| Kotlin | 语言与标准库 | [Apache-2.0](Apache-2.0.txt) · [Kotlin](https://github.com/JetBrains/kotlin) |
| AndroidX Activity、Jetpack Compose 与 Material 3 | 界面、导航与生命周期 | [Apache-2.0](Apache-2.0.txt) · [AndroidX](https://github.com/androidx/androidx) |
| Gradle Wrapper 8.11.1 | 构建工具启动器，随源码分发 | [Apache-2.0](Apache-2.0.txt) · [Gradle](https://github.com/gradle/gradle/tree/v8.11.1) |
| Shizuku API 13.1.5 | `api`、`aidl`、`provider`、`shared` | [MIT](Shizuku-API-MIT.txt) · [上游许可](https://github.com/RikkaApps/Shizuku-API/blob/master/LICENSE) |
| OpenCV 4.10.0 | 图像处理与模板匹配 | [Apache-2.0](Apache-2.0.txt) · [第三方声明](OpenCV-ThirdPartyNotices.txt) · [上游许可](https://github.com/opencv/opencv/blob/4.10.0/LICENSE) |
| LLVM 运行库 | OpenCV Android 包中的 `libc++_shared.so`，Android NDK r25c | [Apache-2.0 WITH LLVM-exception 和上游声明](LLVM-Notices.txt) |
| Microsoft ONNX Runtime Android 1.22.0 | 模型推理 | [MIT](ONNX-Runtime-MIT.txt) · [第三方声明](ONNX-Runtime-ThirdPartyNotices.txt) · [上游许可](https://github.com/microsoft/onnxruntime/blob/v1.22.0/LICENSE) |
| RapidOCR 与 PaddleOCR | 中文文字识别模型 | [Apache-2.0](Apache-2.0.txt) · [RapidOCR](https://github.com/RapidAI/RapidOCR/blob/v1.4.4/LICENSE) · [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR/blob/release/2.7/LICENSE) |

## 模型

带识图资源的构建从 [rapidocr-onnxruntime 1.4.4](https://pypi.org/project/rapidocr-onnxruntime/1.4.4/) 提取 `rapidocr_onnxruntime/models/ch_PP-OCRv4_rec_infer.onnx`。文件内容未改动，APK 中的文件名为 `assets/names.onnx`。安装包不含该 Python 软件包的执行代码。

- Copyright (c) 2021 RapidOCR Authors. All rights reserved.
- Copyright (c) 2021 RapidAI. All rights reserved.
- Copyright (c) 2016 PaddlePaddle Authors. All Rights Reserved.

## 识图素材

部分裁片和匹配区域来自 [OnmyojiAutoScript](https://github.com/nearaura/OnmyojiAutoScript/tree/a9732b93bc643705496fec3d7fbc354e5c6f8bc4)。该项目采用 [GNU GPL 第 3 版](https://github.com/nearaura/OnmyojiAutoScript/blob/a9732b93bc643705496fec3d7fbc354e5c6f8bc4/LICENSE)。游戏名称、商标及画面归各自权利人所有。

- 常规识图的 71 张 PNG 中有 69 张来自该项目。详见[模板清单](../assets/templates.txt)、[来源及改动](../assets/NOTICE.txt)和[许可](../assets/OAS-LICENSE.txt)。
- 结界识图的 105 张模板和匹配数据来自同一项目。详见[模板清单](../realm-assets/realm/templates.txt)、[来源及改动](../realm-assets/realm/NOTICE.txt)和[许可](../realm-assets/realm/OAS-LICENSE.txt)。

## 上游声明

This software is based in part on the work of the Independent JPEG Group.
