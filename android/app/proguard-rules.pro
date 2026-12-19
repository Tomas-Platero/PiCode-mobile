# Project-specific R8 rules. Minification is currently off for release builds; keep this file
# ready for when shrinking is enabled after testing a minified release on a device.
# Keep kotlinx.serialization generated serializers used by the bridge protocol.
-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
-keepclassmembers class dev.picode.mobile.** {
    *** Companion;
}
-keepclasseswithmembers class dev.picode.mobile.** {
    kotlinx.serialization.KSerializer serializer(...);
}
