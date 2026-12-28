# LibADB loads the TLS provider and exportKeyingMaterial via reflection.
-keep class org.conscrypt.OpenSSLProvider { *; }
-keep class org.conscrypt.Conscrypt { *; }
# Started by name through app_process.
-keep class io.github.iokime.padorbit.controller.BuiltinLock { public static void main(java.lang.String[]); }
