"""Stdlib test runner. Synthetic WAV fixtures only, not training data."""
import pathlib, sys, tempfile
sys.path.insert(0, str(pathlib.Path(__file__).parent))
sys.path.insert(0, str(pathlib.Path(__file__).parent / "tests"))
import test_dataset, test_evaluate, test_import, test_batch, test_streaming
count = 0
for mod in [test_dataset, test_evaluate, test_import, test_batch, test_streaming]:
    for name in sorted(dir(mod)):
        if name.startswith("test_"):
            fn = getattr(mod, name)
            try: fn(pathlib.Path(tempfile.mkdtemp()))
            except TypeError: fn()
            count += 1; print("PASS", mod.__name__, name)
print("TOTAL PASS", count)
