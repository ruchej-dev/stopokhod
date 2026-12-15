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

# Glance schedules widget sessions through WorkManager, which instantiates the configured
# InputMerger via Class.newInstance(). WorkManager's consumer rules keep the class itself but
# not its constructors under R8 full mode, so the session job fails with
# InstantiationException and the widget stays on the loading layout forever.
-keep class * extends androidx.work.InputMerger {
    <init>();
}

# Glance recreates action callbacks from their class names via reflection; keep their
# no-arg constructors so widget taps work in the minified release build.
-keep class * extends androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
