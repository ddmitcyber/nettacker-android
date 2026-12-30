from setuptools import setup

# Metadata-only placeholder. Nettacker does `try: import apsw except ImportError: apsw = None`
# and falls back to SQLAlchemy (bridge sets use_apsw_for_sqlite = False).
# No module is shipped so no fake apsw can be imported by accident.
setup(
    name="apsw",
    version="3.50.0.0",
    description="Placeholder APSW metadata package for Android (no native code)",
    py_modules=[],
    python_requires=">=3.8",
)
