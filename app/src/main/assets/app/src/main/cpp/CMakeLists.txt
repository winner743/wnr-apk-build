cmake_minimum_required(VERSION 3.22)
project(wrenchmod LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)

# android/app/src/main/cpp -> five levels up is the project root
get_filename_component(ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../../.." ABSOLUTE)
set(CORE "${ROOT}/core")

add_library(wrenchmod SHARED
    native.cpp
    ${CORE}/Engine.cpp
    ${CORE}/Features.cpp
    ${CORE}/Game.cpp
    ${CORE}/Il2cpp.cpp
    ${CORE}/Log.cpp
    ${CORE}/Platform.cpp
)
target_include_directories(wrenchmod PRIVATE ${CORE})
target_link_libraries(wrenchmod PRIVATE log dl)
