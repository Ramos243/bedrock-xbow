cmake_minimum_required(VERSION 3.22.1)
project(xbowbridge CXX)

set(CMAKE_CXX_STANDARD 17)
find_package(shadowhook REQUIRED CONFIG)

add_library(xbowbridge SHARED bridge.cpp)
target_link_libraries(xbowbridge shadowhook::shadowhook log dl)
