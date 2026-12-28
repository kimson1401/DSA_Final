# B05: Image & Game-Asset Cache Under a Hard Memory Cap

Final Project for **Data Structures and Algorithms (IT013IU)** — Track B (Systems & Algorithmic Analysis)  
**International University – VNU HCMC** | **Instructor:** MSc. Thái Trung Tín

## Team Members
| Full Name | Student ID | Role |
| :--- | :--- | :--- |
| Nguyễn Hoàng Hải | ITCSIU24026 | Team Leader, Complexity Audit, Report & Presentation |
| Huỳnh Kim Sơn | ITCSIU24074 | Core Architecture, Custom Data Structures, GUI & Tests |
| Nguyễn Anh Tuấn | ITCSIU24094 | Experimental Analysis, Verification & Presentation |

## Overview
A self-contained **Java 17** simulation laboratory (zero external libraries) evaluating four variable-size cache eviction policies under a strict **16 MB byte-exact cap** across heterogeneous image/game assets (100 KB – 2.5 MB, variable fetch & decode costs):

| Policy | Custom Data Structure | Eviction Rule | Hit | Miss (Worst / Amortized) | Space |
| :--- | :--- | :--- | :---: | :---: | :---: |
| **FIFO** | HashMap + Singly Linked List | Oldest arrival | $O(1)$ | $O(N)$ / $O(1)$ | $O(N)$ |
| **LRU** | HashMap + Sentinel Doubly Linked List | Least recently used | $O(1)$ | $O(N)$ / $O(1)$ | $O(N)$ |
| **O(1) LFU** | HashMap + Circular Frequency Buckets (2-level DLL) | Lowest frequency, LRU tie-break | $O(1)$ | $O(N)$ / $O(1)$ | $O(N)$ |
| **GreedyDual-Size** | HashMap + Indexed Binary Min-Heap (`pos` handle) | Min $H = L + \text{cost} / \text{sizeMB}$ | $O(\log N)$ | $O(N\log N)$ / $O(\log N)$ | $O(N)$ |

## Benchmark Highlights (50,000 Requests, 16 MB Cap, Seed `2026`)
| Workload | FIFO | LRU | O(1) LFU | GreedyDual-Size |
| :--- | :---: | :---: | :---: | :---: |
| **Sequential Scrolling** | 0.00% / 962.6 s | 0.00% / 962.6 s | 0.00% / 962.6 s | 0.00% / 962.6 s |
| **Repeated Favorites (80/20)** | 39.37% / 671.2 s | 44.38% / 619.1 s | **58.71% / 499.4 s** | 41.47% / 629.3 s *(best p95: 49.1 ms)* |
| **Sudden Scene Change** | 70.65% / 287.6 s | 75.60% / 236.1 s | 42.53% / 576.8 s | **78.71% / 215.2 s** |
| **Random + Bursts** | 52.59% / 456.4 s | 52.67% / 455.5 s | 40.38% / 627.9 s | **53.70% / 450.0 s** |

## Quick Start (JDK 17+)
```bash
cd asset-cache-simulator
.\run.bat            # Launch interactive Swing GUI (Cache Eviction Lab)
.\run.bat test       # Run 78 automated tests (incl. 150k-request Naive oracle)
.\run.bat benchmark  # Run 10k & 50k JIT-warmed benchmarks and export CSVs
