from setuptools import setup

# Placeholder metadata only: no module is shipped, so the real shim in
# app/src/main/python/uvloop.py is the only `uvloop` module on Android.
setup(
    name="uvloop",
    version="0.21.0",
    description="Placeholder uvloop metadata package for Android (module provided by app/src/main/python/uvloop.py)",
    py_modules=[],
    python_requires=">=3.8",
)
