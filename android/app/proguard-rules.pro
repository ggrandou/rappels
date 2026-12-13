# R8 rules of the release build. Keep them narrow: what is kept is neither obfuscated nor shrunk.
# Neither library ships its own rules, and their native code looks up Java classes and members by name.
-keep class ai.onnxruntime.** { *; }
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
