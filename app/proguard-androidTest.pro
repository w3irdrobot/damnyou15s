# Rules for the androidTest APK, used only when running the instrumented
# tests against the minified release build (-PtestBuildType=release).

# error_prone_annotations refers to a Java compiler enum absent from Android.
-dontwarn javax.lang.model.element.Modifier
