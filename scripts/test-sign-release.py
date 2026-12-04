import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


class SignReleaseTest(unittest.TestCase):
    def test_failed_fetch_reports_stderr_and_exit_code_without_stdout(self):
        script = Path(__file__).resolve().with_name("sign-release.py")
        with tempfile.TemporaryDirectory() as temp:
            bws = Path(temp) / "bws"
            bws.write_text(
                "#!/usr/bin/env python3\n"
                "import sys\n"
                "print('{\"value\": \"synthetic-keystore-value\"}')\n"
                "print('Synthetic bws error', file=sys.stderr)\n"
                "sys.exit(7)\n",
                encoding="utf-8",
            )
            bws.chmod(0o700)
            env = os.environ.copy()
            env.pop("BWS_ACCESS_TOKEN", None)
            env["PATH"] = os.pathsep.join((temp, env["PATH"]))
            env["BWS_KEYSTORE_SECRET_ID"] = "00000000-0000-4000-8000-000000000001"

            result = subprocess.run(
                [sys.executable, script], env=env, capture_output=True, text=True
            )

        self.assertEqual(result.returncode, 1)
        self.assertEqual(result.stdout, "")
        self.assertNotIn("synthetic-keystore-value", result.stderr)
        self.assertIn("exit 7", result.stderr)
        self.assertIn("Synthetic bws error", result.stderr)


if __name__ == "__main__":
    unittest.main()
