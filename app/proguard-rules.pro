# ML Kit & Firebase ComponentDiscovery uses reflection to instantiate ComponentRegistrar implementations.
# firebase-components' bundled rule only keeps the class without <init>() / getComponents() in R8 full mode,
# which strips BarcodeRegistrar, TextRegistrar, VisionCommonRegistrar and CommonComponentRegistrar constructors
# and causes NullPointerException on BarcodeScanning.getClient() in release APKs.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
    java.util.List getComponents();
}

-keep class com.google.mlkit.common.internal.MlKitInitProvider {
    <init>();
}

-keep class com.google.mlkit.common.internal.MlKitComponentDiscoveryService {
    <init>();
}

# Retrofit suspend functions return Object at JVM level with actual response type in Continuation<? super T>.
# In R8 full mode, if a response DTO's fields aren't read directly (e.g. ProductMutationResponse, CoupleLinkResponse),
# R8 strips the DTO and rewrites the generic Signature to Object, causing:
# "Unable to create converter for class java.lang.Object".
-keep,allowobfuscation interface com.example.hifa.franco.calegari.core.network.HifaApiService {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation @kotlinx.serialization.Serializable class com.example.hifa.franco.calegari.data.model.** {
    public static ** Companion;
}
-keepclassmembers,allowobfuscation class com.example.hifa.franco.calegari.data.model.*$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# Glance ActionCallbacks are instantiated reflectively with zero-argument constructors.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

-keep,allowobfuscation @kotlinx.serialization.Serializable class com.example.hifa.franco.calegari.core.updater.** {
    public static ** Companion;
}
-keepclassmembers,allowobfuscation class com.example.hifa.franco.calegari.core.updater.*$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

