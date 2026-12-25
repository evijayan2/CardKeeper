# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in proguard-android-optimize.txt

-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod

# Bouncy Castle
-dontwarn org.bouncycastle.**

# ML Kit / Firebase ComponentRegistrar classes are instantiated reflectively
# by MlKitComponentDiscoveryService using their no-arg constructor.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
