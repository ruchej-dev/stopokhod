# Project specific ProGuard rules.

# protobuf-javalite generated messages are parsed via reflection over their fields
# (`schemaVersion_` etc.). R8 renaming or removing those fields breaks every DataStore read in
# the minified release build (found by the macrobenchmark run, docs/REFACTOR_PLAN.md R4.4).
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite$Builder {
    <fields>;
}
