cmake_minimum_required(VERSION 3.20)
project(LiteCode VERSION 1.0.0 LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Find or specify GLFW
find_package(glfw3 3.3 QUIET)
if(NOT glfw3_FOUND)
    # Check MSYS2 / MinGW location
    find_library(GLFW_LIB NAMES glfw3 glfw PATHS "C:/msys64/mingw64/lib")
    find_path(GLFW_INCLUDE_DIR NAMES GLFW/glfw3.h PATHS "C:/msys64/mingw64/include")
endif()

# ImGui sources
set(IMGUI_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/imgui")
set(IMGUI_SOURCES
    ${IMGUI_DIR}/imgui.cpp
    ${IMGUI_DIR}/imgui_demo.cpp
    ${IMGUI_DIR}/imgui_draw.cpp
    ${IMGUI_DIR}/imgui_tables.cpp
    ${IMGUI_DIR}/imgui_widgets.cpp
    ${IMGUI_DIR}/backends/imgui_impl_glfw.cpp
    ${IMGUI_DIR}/backends/imgui_impl_opengl3.cpp
)

# TextEditor source
set(TEXT_EDITOR_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/ImGuiColorTextEdit")
set(TEXT_EDITOR_SOURCES
    ${TEXT_EDITOR_DIR}/TextEditor.cpp
)

# Application sources
set(APP_SOURCES
    src/main.cpp
    src/exec/ProcessRunner.cpp
    src/editor/EditorManager.cpp
    src/editor/SyntaxDefinitions.cpp
    src/ui/AppWindow.cpp
    src/ui/FileTreePanel.cpp
    src/ui/TerminalPanel.cpp
    src/ui/StatusBar.cpp
)

add_executable(litecode
    ${APP_SOURCES}
    ${IMGUI_SOURCES}
    ${TEXT_EDITOR_SOURCES}
)

target_include_directories(litecode PRIVATE
    src
    ${IMGUI_DIR}
    ${IMGUI_DIR}/backends
    ${TEXT_EDITOR_DIR}
)

if(glfw3_FOUND)
    target_link_libraries(litecode PRIVATE glfw)
elseif(GLFW_LIB AND GLFW_INCLUDE_DIR)
    target_include_directories(litecode PRIVATE ${GLFW_INCLUDE_DIR})
    target_link_libraries(litecode PRIVATE ${GLFW_LIB})
else()
    message(FATAL_ERROR "GLFW could not be located!")
endif()

if(WIN32)
    target_link_libraries(litecode PRIVATE
        opengl32
        gdi32
        dwmapi
        psapi
    )
    # Target Windows subsytem if needed or console for logs
    # set_target_properties(litecode PROPERTIES WIN32_EXECUTABLE TRUE)
else()
    target_link_libraries(litecode PRIVATE
        GL
        dl
        pthread
    )
endif()
