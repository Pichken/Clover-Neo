# Detelina

A clean imageboard browser for Android. Kotlin, Jetpack Compose, Media3.

- `core/`: parsing, filters and saved data, plain Kotlin with unit tests
- `data/`: network, storage, background checks
- `ui/`: screens and themes

Posting is not supported yet. It belongs behind `Site.canPost` in `core/Site.kt`.
