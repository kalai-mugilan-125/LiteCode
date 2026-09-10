#pragma once

#include <string>
#include <vector>
#include <deque>
#include <mutex>
#include <thread>
#include <atomic>
#include <chrono>
#include <functional>

#ifdef _WIN32
#include <windows.h>
#else
#include <sys/types.h>
#include <unistd.h>
#endif

namespace LiteCode {

enum class OutputType {
    Stdout,
    Stderr,
    SystemInfo,
    Command
};

struct OutputLine {
    OutputType type;
    std::string text;
    std::chrono::system_clock::time_point timestamp;
};

class ProcessRunner {
public:
    ProcessRunner();
    ~ProcessRunner();

    // Start a subprocess asynchronously
    bool Start(const std::string& command, const std::string& workingDirectory = "");

    // Forcefully or gracefully stop running process
    void Stop();

    // Query status
    bool IsRunning() const { return m_isRunning.load(); }
    int GetExitCode() const { return m_exitCode.load(); }
    double GetExecutionDurationSeconds() const;
    std::string GetCurrentCommand() const { return m_currentCommand; }

    // Fetch new output lines since last call (thread-safe)
    std::vector<OutputLine> PopRecentOutput();

    // Direct access to all stored output (with a maximum capacity)
    std::vector<OutputLine> GetAllOutput() const;

    // Clear output buffer
    void ClearOutput();

    static constexpr size_t MAX_OUTPUT_LINES = 10000;

private:
    void AppendLine(OutputType type, const std::string& line);
    void ReaderThreadFunc();

    std::atomic<bool> m_isRunning{false};
    std::atomic<int> m_exitCode{0};
    std::string m_currentCommand;
    std::chrono::steady_clock::time_point m_startTime;
    std::chrono::steady_clock::time_point m_endTime;

    mutable std::mutex m_outputMutex;
    std::deque<OutputLine> m_allOutput;
    std::vector<OutputLine> m_recentOutput;

    std::thread m_workerThread;

#ifdef _WIN32
    HANDLE m_hProcess{nullptr};
    HANDLE m_hThread{nullptr};
    HANDLE m_hStdOutRead{nullptr};
    HANDLE m_hStdErrRead{nullptr};
#else
    pid_t m_pid{-1};
    int m_pipeStdout{-1};
    int m_pipeStderr{-1};
#endif
};

} // namespace LiteCode
