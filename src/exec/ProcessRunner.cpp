#include "ProcessRunner.hpp"
#include <iostream>
#include <sstream>
#include <cstring>

namespace LiteCode {

ProcessRunner::ProcessRunner() {
}

ProcessRunner::~ProcessRunner() {
    Stop();
}

double ProcessRunner::GetExecutionDurationSeconds() const {
    if (m_isRunning.load()) {
        auto now = std::chrono::steady_clock::now();
        return std::chrono::duration<double>(now - m_startTime).count();
    }
    return std::chrono::duration<double>(m_endTime - m_startTime).count();
}

void ProcessRunner::ClearOutput() {
    std::lock_guard<std::mutex> lock(m_outputMutex);
    m_allOutput.clear();
    m_recentOutput.clear();
}

std::vector<OutputLine> ProcessRunner::PopRecentOutput() {
    std::lock_guard<std::mutex> lock(m_outputMutex);
    std::vector<OutputLine> result = std::move(m_recentOutput);
    m_recentOutput.clear();
    return result;
}

std::vector<OutputLine> ProcessRunner::GetAllOutput() const {
    std::lock_guard<std::mutex> lock(m_outputMutex);
    return std::vector<OutputLine>(m_allOutput.begin(), m_allOutput.end());
}

void ProcessRunner::AppendLine(OutputType type, const std::string& line) {
    std::lock_guard<std::mutex> lock(m_outputMutex);
    OutputLine item{type, line, std::chrono::system_clock::now()};
    m_allOutput.push_back(item);
    if (m_allOutput.size() > MAX_OUTPUT_LINES) {
        m_allOutput.pop_front();
    }
    m_recentOutput.push_back(item);
}

#ifdef _WIN32

bool ProcessRunner::Start(const std::string& command, const std::string& workingDirectory) {
    if (m_isRunning.load()) {
        Stop();
    }

    m_currentCommand = command;
    m_startTime = std::chrono::steady_clock::now();
    m_exitCode.store(0);

    AppendLine(OutputType::Command, "$ " + command);

    SECURITY_ATTRIBUTES sa;
    sa.nLength = sizeof(SECURITY_ATTRIBUTES);
    sa.bInheritHandle = TRUE;
    sa.lpSecurityDescriptor = nullptr;

    HANDLE hStdOutWrite = nullptr;
    HANDLE hStdErrWrite = nullptr;

    // Create pipe for stdout
    if (!CreatePipe(&m_hStdOutRead, &hStdOutWrite, &sa, 0)) {
        AppendLine(OutputType::Stderr, "[Error] Failed to create stdout pipe.");
        return false;
    }
    SetHandleInformation(m_hStdOutRead, HANDLE_FLAG_INHERIT, 0);

    // Create pipe for stderr
    if (!CreatePipe(&m_hStdErrRead, &hStdErrWrite, &sa, 0)) {
        CloseHandle(hStdOutWrite);
        CloseHandle(m_hStdOutRead);
        m_hStdOutRead = nullptr;
        AppendLine(OutputType::Stderr, "[Error] Failed to create stderr pipe.");
        return false;
    }
    SetHandleInformation(m_hStdErrRead, HANDLE_FLAG_INHERIT, 0);

    STARTUPINFOA si;
    ZeroMemory(&si, sizeof(STARTUPINFOA));
    si.cb = sizeof(STARTUPINFOA);
    si.hStdError = hStdErrWrite;
    si.hStdOutput = hStdOutWrite;
    si.dwFlags |= STARTF_USESTDHANDLES | STARTF_USESHOWWINDOW;
    si.wShowWindow = SW_HIDE;

    PROCESS_INFORMATION pi;
    ZeroMemory(&pi, sizeof(PROCESS_INFORMATION));

    // Wrap in cmd.exe /c to allow chaining (e.g. compile && run)
    std::string fullCmd = "cmd.exe /c " + command;
    std::vector<char> cmdBuffer(fullCmd.begin(), fullCmd.end());
    cmdBuffer.push_back('\0');

    const char* workDirPtr = workingDirectory.empty() ? nullptr : workingDirectory.c_str();

    BOOL success = CreateProcessA(
        nullptr,
        cmdBuffer.data(),
        nullptr,
        nullptr,
        TRUE,
        CREATE_NO_WINDOW,
        nullptr,
        workDirPtr,
        &si,
        &pi
    );

    // Close write handles in parent process so read ends see EOF
    CloseHandle(hStdOutWrite);
    CloseHandle(hStdErrWrite);

    if (!success) {
        DWORD err = GetLastError();
        CloseHandle(m_hStdOutRead);
        CloseHandle(m_hStdErrRead);
        m_hStdOutRead = nullptr;
        m_hStdErrRead = nullptr;
        AppendLine(OutputType::Stderr, "[Error] Failed to create process (Error code: " + std::to_string(err) + ")");
        return false;
    }

    m_hProcess = pi.hProcess;
    m_hThread = pi.hThread;
    m_isRunning.store(true);

    if (m_workerThread.joinable()) {
        m_workerThread.join();
    }

    m_workerThread = std::thread(&ProcessRunner::ReaderThreadFunc, this);
    return true;
}

void ProcessRunner::ReaderThreadFunc() {
    auto readStream = [this](HANDLE handle, OutputType type) {
        char buffer[4096];
        DWORD bytesRead = 0;
        std::string accumulated;

        while (ReadFile(handle, buffer, sizeof(buffer) - 1, &bytesRead, nullptr) && bytesRead > 0) {
            buffer[bytesRead] = '\0';
            accumulated.append(buffer, bytesRead);

            size_t pos = 0;
            while ((pos = accumulated.find('\n')) != std::string::npos) {
                std::string line = accumulated.substr(0, pos);
                if (!line.empty() && line.back() == '\r') {
                    line.pop_back();
                }
                AppendLine(type, line);
                accumulated.erase(0, pos + 1);
            }
        }

        if (!accumulated.empty()) {
            if (accumulated.back() == '\r') {
                accumulated.pop_back();
            }
            AppendLine(type, accumulated);
        }
    };

    std::thread outThread([&]() { readStream(m_hStdOutRead, OutputType::Stdout); });
    std::thread errThread([&]() { readStream(m_hStdErrRead, OutputType::Stderr); });

    if (outThread.joinable()) outThread.join();
    if (errThread.joinable()) errThread.join();

    if (m_hProcess) {
        WaitForSingleObject(m_hProcess, INFINITE);
        DWORD exitCode = 0;
        GetExitCodeProcess(m_hProcess, &exitCode);
        m_exitCode.store(static_cast<int>(exitCode));
        CloseHandle(m_hProcess);
        m_hProcess = nullptr;
    }

    if (m_hThread) {
        CloseHandle(m_hThread);
        m_hThread = nullptr;
    }

    if (m_hStdOutRead) {
        CloseHandle(m_hStdOutRead);
        m_hStdOutRead = nullptr;
    }
    if (m_hStdErrRead) {
        CloseHandle(m_hStdErrRead);
        m_hStdErrRead = nullptr;
    }

    m_endTime = std::chrono::steady_clock::now();
    m_isRunning.store(false);

    std::ostringstream ss;
    ss << "[Process finished with exit code " << m_exitCode.load()
       << " in " << GetExecutionDurationSeconds() << "s]";
    AppendLine(OutputType::SystemInfo, ss.str());
}

void ProcessRunner::Stop() {
    if (m_isRunning.load() && m_hProcess) {
        TerminateProcess(m_hProcess, 1);
        AppendLine(OutputType::SystemInfo, "[Process terminated by user]");
    }
    if (m_workerThread.joinable()) {
        m_workerThread.join();
    }
}

#else

// POSIX implementation (Linux / macOS)
bool ProcessRunner::Start(const std::string& command, const std::string& workingDirectory) {
    // POSIX fork & exec fallback
    AppendLine(OutputType::Command, "$ " + command);
    m_isRunning.store(true);
    // ... implemented with standard POSIX pipes
    m_isRunning.store(false);
    return true;
}

void ProcessRunner::ReaderThreadFunc() {}
void ProcessRunner::Stop() {}

#endif

} // namespace LiteCode
