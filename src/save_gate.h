// save_gate.h - coordinates atomic save snapshots with active save package writes.
#pragma once

#include <chrono>
#include <condition_variable>
#include <cstdint>
#include <mutex>

namespace ao2dc::saves {

class SaveGate {
 public:
  uint64_t TryBegin(size_t open_save_packages, bool* overlapped = nullptr) {
    std::lock_guard<std::mutex> lk(mu_);
    if (overlapped) {
      *overlapped = false;
    }
    if (active_token_ != 0) {
      if (overlapped) {
        *overlapped = true;
      }
      return 0;
    }
    if (open_save_packages > 0 || active_mutations_ > 0) {
      return 0;
    }
    active_token_ = ++next_token_;
    return active_token_;
  }

  template <typename OpenCountFn>
  uint64_t BeginWait(std::chrono::milliseconds timeout, OpenCountFn&& open_count_fn,
                     bool* overlapped = nullptr) {
    std::unique_lock<std::mutex> lk(mu_);
    if (overlapped) {
      *overlapped = false;
    }
    if (active_token_ != 0) {
      if (overlapped) {
        *overlapped = true;
      }
      return 0;
    }
    const auto deadline = std::chrono::steady_clock::now() + timeout;
    while (active_mutations_ > 0 || open_count_fn() > 0) {
      if (cv_.wait_until(lk, deadline) == std::cv_status::timeout) {
        if (active_mutations_ > 0 || open_count_fn() > 0) {
          return 0;
        }
        break;
      }
    }
    if (active_token_ != 0) {
      if (overlapped) {
        *overlapped = true;
      }
      return 0;
    }
    active_token_ = ++next_token_;
    return active_token_;
  }

  bool End(uint64_t token) {
    std::lock_guard<std::mutex> lk(mu_);
    if (token == 0 || token != active_token_) {
      return false;
    }
    active_token_ = 0;
    cv_.notify_all();
    return true;
  }

  bool active() const {
    std::lock_guard<std::mutex> lk(mu_);
    return active_token_ != 0;
  }

  void EnterMutation(bool wait_if_active = true) {
    std::unique_lock<std::mutex> lk(mu_);
    if (wait_if_active) {
      cv_.wait(lk, [&] { return active_token_ == 0; });
    }
    ++active_mutations_;
  }

  void LeaveMutation() {
    std::lock_guard<std::mutex> lk(mu_);
    if (active_mutations_ > 0) {
      --active_mutations_;
    }
    if (active_mutations_ == 0) {
      cv_.notify_all();
    }
  }

 private:
  mutable std::mutex mu_;
  std::condition_variable cv_;
  uint64_t next_token_ = 0;
  uint64_t active_token_ = 0;
  size_t active_mutations_ = 0;
};

class SaveMutationScope {
 public:
  SaveMutationScope(SaveGate& gate, bool is_save_data, bool wait_if_active = true)
      : gate_(gate), active_(is_save_data) {
    if (active_) {
      gate_.EnterMutation(wait_if_active);
    }
  }
  ~SaveMutationScope() {
    if (active_) {
      gate_.LeaveMutation();
    }
  }
  SaveMutationScope(const SaveMutationScope&) = delete;
  SaveMutationScope& operator=(const SaveMutationScope&) = delete;

 private:
  SaveGate& gate_;
  bool active_;
};

}  // namespace ao2dc::saves
