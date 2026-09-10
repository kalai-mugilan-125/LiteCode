#pragma once

#include <string>

namespace LiteCode {

class EditorManager;

class StatusBar {
public:
    StatusBar(EditorManager& editorManager);
    ~StatusBar();

    void Render();

private:
    double GetCurrentMemoryUsageMB() const;

    EditorManager& m_editorManager;
};

} // namespace LiteCode
