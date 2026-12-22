#!/usr/bin/env bash
# Sets the shared staff password for one environment (docs/checklist.md, Phase 8).
#
#   bash api/scripts/set-staff-password.sh [staging|production]
#
# Run this script in your own terminal (Git Bash on Windows).
# The script asks for the password. It does not show the password when you type it.
# The script makes an Argon2id hash of the password (./gradlew hashStaffPassword).
# The script stores only the hash in Secrets Manager (<project>-<env>/api/staff-password-hash).
# The script does not write the password to a file or to the screen.
# To change the password, run the script again.
# The API tasks use the new hash when they start again.
#
# Before you start, log in to AWS: aws sso login --profile rajdurbar

set -euo pipefail

env_name="${1:-staging}"
case "$env_name" in
  staging | production) ;;
  *) echo "Usage: $0 [staging|production]" >&2; exit 2 ;;
esac

profile="${AWS_PROFILE:-rajdurbar}"
secret_id="rajdurbar-${env_name}/api/staff-password-hash"
api_dir="$(cd "$(dirname "$0")/.." && pwd)"

if [ ! -t 0 ]; then
  echo "Run this script in your own terminal. The script must read the password from the keyboard." >&2
  exit 1
fi

# Stop before the password prompt if the AWS login or the secret is not available.
if ! aws secretsmanager describe-secret --profile "$profile" --secret-id "$secret_id" >/dev/null; then
  echo "Cannot get secret $secret_id. Log in first: aws sso login --profile $profile" >&2
  exit 1
fi

echo "Set the $env_name staff password. Use 12 or more characters. Three or four random words are good."
IFS= read -r -s -p "New staff password: " password; echo
IFS= read -r -s -p "Same again: " again; echo
if [ "$password" != "$again" ]; then
  echo "The two passwords are different. Nothing changed." >&2
  exit 1
fi
unset again

# Gradle has no console. Thus, the hasher reads the password from stdin.
# The hasher also checks the length rules.
# The hasher writes its prompt to stderr. The script shows stderr only if an error occurs.
errors="$(mktemp)"
trap 'rm -f "$errors"' EXIT
if ! hash="$(printf '%s\n' "$password" | (cd "$api_dir" && ./gradlew -q --console=plain hashStaffPassword) 2>"$errors")"; then
  unset password
  # The first line gives the reason from the hasher. The other lines come from Gradle.
  sed 's/^New staff password (it will show as you type): //' "$errors" | grep -m1 . >&2 || true
  echo "Nothing changed." >&2
  exit 1
fi
unset password

case "$hash" in
  *[[:space:]]*) echo "Unexpected output from hashStaffPassword. Nothing changed." >&2; exit 1 ;;
  '$argon2id$'*) ;;
  *) echo "Unexpected output from hashStaffPassword. Nothing changed." >&2; exit 1 ;;
esac

version="$(aws secretsmanager put-secret-value --profile "$profile" --secret-id "$secret_id" \
  --secret-string "$hash" --query VersionId --output text)"
unset hash

echo "Done: $env_name staff password stored as a hash (secret version $version)."
