# Regole R8 per la build di release.
# Room e Compose portano gia' le proprie regole nei rispettivi .aar,
# quindi qui di solito non serve nulla. Aggiungi regole solo se una build
# release crasha con ClassNotFoundException o NoSuchMethodException.

# Mantiene i nomi dei file/riga negli stack trace dei crash: senza questo,
# i report di errore diventano illeggibili.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
