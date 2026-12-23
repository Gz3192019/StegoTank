# StegoTank R8 规则（v1.0.29）
# 说明：`-keep,includedescriptorclasses` 会触发 R8 9.4.24 的 shaking NPE，改用普通 keep。
# v1.0.29 起返回栈改为轻量字符串编码（无 kotlinx-serialization / parcelize），旧规则一并移除。

-keepattributes *Annotation*, InnerClasses, Signature, Exceptions