# Keeps Gradle's downloads inside this project. Usage: source scripts/env.sh
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && (pwd -W 2>/dev/null || pwd))"
export GRADLE_USER_HOME="$ROOT/.gradle-home"
[ -d "C:/Program Files/Eclipse Adoptium/jdk-21.0.11.10-hotspot" ] && export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.11.10-hotspot"
true
