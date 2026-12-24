"""Reads payment amounts (one per line) and compares them with the training amounts using PSI."""
import sys
import numpy as np

import train

def psi(expected, actual):
    edges = np.quantile(expected, np.linspace(0, 1, 11))[1:-1]
    share = lambda x: np.clip(np.bincount(np.searchsorted(edges, x), minlength=10) / len(x), 1e-4, None)
    e, a = share(expected), share(actual)
    return float(np.sum((a - e) * np.log(a / e)))

def main():
    live = np.array([float(line) for line in sys.stdin if line.strip()])
    if len(live) < 100:
        raise SystemExit(f"Need at least 100 payments, got {len(live)}")
    trained = train.make_data()[0][:36000, 0]  # column 0 is amount; first 60% is the training split
    score = psi(trained, live)
    level = "no major shift" if score < 0.1 else "moderate shift" if score < 0.25 else "large shift"
    print(f"payments: {len(live)}")
    print(f"median amount: training {np.median(trained):.0f}, live {np.median(live):.0f}")
    print(f"PSI: {score:.2f} ({level})")

if __name__ == "__main__":
    main()
