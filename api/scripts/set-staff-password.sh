#!/usr/bin/env bash
# Sets the shared staff password for an environment (docs/checklist.md, Phase 8).
#
#   bash api/scripts/set-staff-password.sh [staging|production]
#
# Run it in your own terminal (Git Bash on Windows): it asks for the password
# with typing hidden, hashes it with Argon2id (./gradlew hashStaffPassword) and
# stores ONLY the hash in Secrets Manager (<project>-<env>/api/staff-password-hash).
# The password itself is never written anywhere. Running it again replaces it;
# running API tasks pick the new hash up when they next start.
#
# Needs: AWS login for the profile (aws sso login --profile rajdurbar).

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
  echo "Run this in your own terminal: it needs to read the password from the keyboard." >&2
  exit 1
fi

# Fail before asking for the password if the login or secret isn't there.
if ! aws secretsmanager describe-secret --profile "$profile" --secret-id "$secret_id" >/dev/null; then
  echo "Can't reach secret $secret_id. Log in first: aws sso login --profile $profile" >&2
  exit 1
fi

echo "Setting the $env_name staff password. At least 12 characters; three or four random words work well."
IFS= read -r -s -p "New staff password: " password; echo
IFS= read -r -s -p "Same again: " again; echo
if [ "$password" != "$again" ]; then
  echo "The two passwords don't match. Nothing changed." >&2
  exit 1
fi
unset again

# The hasher reads the password from stdin (no console under Gradle) and checks
# the length rules itself. Its prompt goes to stderr, so keep stderr for errors only.
errors="$(mktemp)"
trap 'rm -f "$errors"' EXIT
if ! hash="$(printf '%s\n' "$password" | (cd "$api_dir" && ./gradlew -q --console=plain hashStaffPassword) 2>"$errors")"; then
  unset password
  # First line is the hasher's reason (after its unused prompt); the rest is Gradle noise.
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
