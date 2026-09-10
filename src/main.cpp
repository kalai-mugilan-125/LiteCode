#include "ui/AppWindow.hpp"
#include <iostream>

int main(int argc, char** argv) {
    LiteCode::AppWindow app;

    if (!app.Initialize(1360, 860, "LiteCode - Fast Cross-Platform Code Editor (Strict No-AI)")) {
        std::cerr << "Failed to initialize LiteCode application." << std::endl;
        return 1;
    }

    app.Run();

    return 0;
}
