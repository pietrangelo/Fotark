cmake_minimum_required(VERSION 3.22)
project(sonda C)
add_library(sonda SHARED sonda.c jni.c)
target_compile_options(sonda PRIVATE -Wall -Wextra -Werror)
