# R8 rules for SerieusTracker. Libraries (OkHttp, Coil, AndroidX) ship their own consumer rules.

# Keep file and line numbers so stack traces from release builds can be read with mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Source.name is written to and read from the export file ("source": "anilist" / "plex"),
# so the enum and its constant names must survive shrinking unchanged.
-keep enum com.mlw.serieustracker.data.Source { *; }
