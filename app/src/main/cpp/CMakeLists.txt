cmake_minimum_required(VERSION 3.22)
project(tabls LANGUAGES CXX)
add_library(tabls SHARED bridge.cpp)
target_compile_options(tabls PRIVATE -std=c++23 -Wall -Wextra)
