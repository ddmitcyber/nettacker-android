"""uvloop shim for Android.

OWASP Nettacker imports uvloop unconditionally on non-Windows platforms
(nettacker/core/lib/http.py). uvloop has no Android wheel, so this shim
provides the tiny API surface Nettacker uses and falls back to the standard
asyncio event loop policy.
"""

import asyncio

__version__ = "0.0.0-shim"


class EventLoopPolicy(asyncio.DefaultEventLoopPolicy):
    """Drop-in replacement for uvloop.EventLoopPolicy using asyncio."""


def install():
    asyncio.set_event_loop_policy(EventLoopPolicy())


def new_event_loop():
    return asyncio.new_event_loop()


def run(coro, *, loop=None, **kwargs):
    return asyncio.run(coro)
