cmake_minimum_required(VERSION 3.22.1)
project(capri_local_runtime LANGUAGES C CXX)

# This bridge deliberately builds without fetching third-party code. llama.cpp
# is integrated only after its pinned source revision and license are reviewed.
add_library(capri_local_runtime SHARED capri_local_runtime.cpp)
target_compile_features(capri_local_runtime PRIVATE cxx_std_17)
target_compile_options(capri_local_runtime PRIVATE -Wall -Wextra -Werror)
find_library(log-lib log)
target_link_libraries(capri_local_runtime PRIVATE ${log-lib})
