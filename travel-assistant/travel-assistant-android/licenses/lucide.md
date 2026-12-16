# 安卓客户端图标来源

`app/src/main/res/drawable/ta_*.xml` 使用 [Lucide 静态图标](https://lucide.dev/guide/static) 的 [lucide-static@0.539.0](https://www.npmjs.com/package/lucide-static/v/0.539.0)。源文件是该发行包 `icons/` 目录下的 SVG。图标已转为 Android VectorDrawable，保留 24 × 24 画布、圆头圆角和透明填充，描边宽度改为 1.5，颜色由界面设置。

图标名去掉 `ta_` 前缀，并将下划线换为连字符，即为源 SVG 文件名。下列两项除外：

| 安卓资源 | Lucide 源文件 |
| --- | --- |
| `ta_more_horizontal` | `ellipsis.svg` |
| `ta_train` | `train-front.svg` |

授权文件：[Lucide（ISC）](lucide-static.txt) 来自上述发行包的 `LICENSE`；部分图标源自 Feather，另附 [Feather（MIT）](feather-icons.txt) 的[原始许可](https://github.com/feathericons/feather/blob/v4.29.2/LICENSE)。再分发时请保留两份版权及许可声明。
