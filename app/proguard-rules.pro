# Libraries used here ship their own rules.

# The card reader finds its parts by class name and creates them with their empty constructor.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
