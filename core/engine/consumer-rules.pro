# Preserve GeckoView JNI / reflection entry points if R8 minification is enabled later.
-keep class org.mozilla.gecko.** { *; }
-keep class org.mozilla.geckoview.** { *; }
