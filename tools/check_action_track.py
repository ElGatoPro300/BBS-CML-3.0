"""Check paused action bindings; --client also checks saved tracks and UI in Minecraft."""
import sys
from check_java_fixture import run_fixture

if __name__ == "__main__":
    run_fixture("ActionTrackCheck", "--client" in sys.argv)
