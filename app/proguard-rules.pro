# LibADB loads the TLS provider and exportKeyingMaterial via reflection.
-keep class org.conscrypt.OpenSSLProvider { *; }
-keep class org.conscrypt.Conscrypt { *; }