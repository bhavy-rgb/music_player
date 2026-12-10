cmake_minimum_required(VERSION 3.20)
project(scorp_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(SCORP_BUILD_JNI "Build the JNI bridge for the Kotlin app" ON)
option(SCORP_BUILD_CLI "Build the scorp_cli smoke-test harness" ON)

set(SCORP_SOURCES src/engine.cpp)
if(SCORP_BUILD_JNI)
    list(APPEND SCORP_SOURCES src/jni_bridge.cpp)
endif()

add_library(scorp_engine SHARED ${SCORP_SOURCES})
target_include_directories(scorp_engine PRIVATE include third_party)
# No feature macros: MA_NO_RESOURCE_MANAGER removes ma_sound_init_from_file
# (the engine loads through the resource manager), and MA_NO_ENCODING drags the
# WAV reader into a half-built configuration on MSVC. Defaults are the
# well-tested path.


if(SCORP_BUILD_JNI)
    find_package(JNI REQUIRED)
    target_include_directories(scorp_engine PRIVATE ${JNI_INCLUDE_DIRS})
endif()

if(MSVC)
    target_compile_options(scorp_engine PRIVATE /W4 /permissive-)
    target_link_libraries(scorp_engine PRIVATE ole32 winmm)
else()
    target_compile_options(scorp_engine PRIVATE -Wall -Wextra -Wno-unused-parameter)
    find_package(Threads REQUIRED)
    target_link_libraries(scorp_engine PRIVATE Threads::Threads ${CMAKE_DL_LIBS})
endif()

set_target_properties(scorp_engine PROPERTIES OUTPUT_NAME "scorp_engine")

if(SCORP_BUILD_CLI)
    add_executable(scorp_cli tools/scorp_cli.cpp)
    target_link_libraries(scorp_cli PRIVATE scorp_engine)
    target_include_directories(scorp_cli PRIVATE include)
endif()
