# Sin fichero y línea, Crashlytics no puede dar la traza completa.
-keepattributes SourceFile,LineNumberTable

# El tipo de un error no fatal viaja como texto, que Crashlytics no desofusca.
-keepnames class * extends java.lang.Throwable
