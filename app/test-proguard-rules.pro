# Error Prone's @IncompatibleModifiers metadata references javac's Modifier enum.
# This compile-time annotation metadata is not part of the Android runtime API.
-dontwarn javax.lang.model.element.Modifier
