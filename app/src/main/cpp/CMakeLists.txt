cmake_minimum_required(VERSION 3.22.1)
project(violinaudio LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Oboe comes as a prefab package from the com.google.oboe:oboe AAR (see app/build.gradle.kts).
find_package(oboe REQUIRED CONFIG)

add_library(violinaudio SHARED
        native-lib.cpp
        AudioEngine.cpp)

target_compile_options(violinaudio PRIVATE -Wall -Wextra -O2 -ffast-math)
target_link_libraries(violinaudio oboe::oboe log)
