# Raj Durbar: project checklist

Work through this top to bottom. It's built to span several days: each phase can be stopped
safely at its end, and **⏸ = safe place to pause**. Tick boxes as you go (`[ ]` → `[x]`). GitHub
shows them as checkboxes and counts progress. Add a line to the [progress log](#progress-log)
at the end of each session.

Detailed steps: [dns-migration.md](dns-migration.md) (DNS, domain, email) ·
[aws-setup.md](aws-setup.md) (account) · [hld.md](hld.md) (design) ·
[requirements.md](requirements.md) (what we're building).

**Never needed in a hurry:** every phase until 9 leaves the Wix site and `info@` email working.

---

## Phase 0: Planning ✅

- [x] Requirements agreed: [requirements.md](requirements.md) (PR #1)
- [x] High-level design: [hld.md](hld.md) (PR #2)
- [x] Website designs exported to `docs/design/`
- [x] DNS Terraform + runbook + this checklist reviewed and merged (PR #3)

## Phase 1: AWS account and bootstrap

Mostly done earlier. Confirm each item still holds.

- [x] Root user has MFA and no access keys ([aws-setup §2](aws-setup.md#2-lock-down-root))
- [x] Identity Center login works: `aws sso login --profile rajdurbar`, then `aws sts get-caller-identity` shows the account
- [x] Bootstrap applied, and its state is in S3 (`infra/bootstrap/backend.tf` exists)
- [ ] Budget and security alert emails confirmed (the *Confirm subscription* links were clicked). 2 Dec: security-alert subscriptions had lapsed unconfirmed; re-create with `terraform apply` in `infra/bootstrap`, then click both links
- [x] GitHub repo variables set: `AWS_REGION`, `AWS_PLAN_ROLE_ARN`, `AWS_DEPLOY_ROLE_ARN`, `TF_STATE_BUCKET`
- [x] GitHub environments `staging` and `production` exist, limited to `main`; `production` has you as required reviewer (2 Dec 2026)

⏸

## Phase 2: Move DNS from Wix to Route 53 (website and email unchanged)

Runbook steps 1–5. Allow about 1 hour, then up to 48 hours for the change to spread.

**Prepare**
- [x] Wix → Domains → Manage DNS Records: every row compared with the [record table](dns-migration.md#whats-in-the-zone)
- [x] Any extra records added to `infra/modules/dns/main.tf` (or none found): none found, 17 Nov 2026
- [x] Old nameservers written down for rollback: `ns14.wixdns.net`, `ns15.wixdns.net`

**Create the zone** (`infra/envs/shared`)
- [x] `backend.hcl` created from the example with the state bucket name
- [x] `terraform init -backend-config=backend.hcl`
- [x] `terraform plan -out shared.tfplan` **only creates**, destroys nothing (about 20 resources)
- [x] `terraform apply shared.tfplan` (20 added, 17 Nov 2026)
- [x] Four Route 53 nameservers copied from `terraform output name_servers`:
      `ns-1416.awsdns-49.org` `ns-1870.awsdns-41.co.uk` `ns-267.awsdns-33.com` `ns-740.awsdns-28.net`

**Check before switching** (`nslookup … <route53-ns>`)
- [x] MX → `rajdurbar-co-uk.mail.protection.outlook.com`
- [x] TXT → one SPF record + the `NETORGFT…` record
- [x] A → the three Wix IPs
- [x] `www` CNAME → `cdn3.wixdns.net`
- [x] `autodiscover` CNAME → `autodiscover.outlook.com`

⏸ (nothing has changed for anyone yet)

**Switch** (quiet time)
- [x] GoDaddy → Nameservers → *I'll use my own* → four Route 53 nameservers saved. Date/time: 17 Nov 2026 23:14

**Verify same day**
- [x] `nslookup -type=NS rajdurbar.co.uk 1.1.1.1` lists `awsdns` servers
- [x] `https://rajdurbar.co.uk` and `https://www.rajdurbar.co.uk` show the Wix site, with a padlock
- [x] Email **to** `info@` from Gmail arrives
- [x] Email **from** `info@` to Gmail arrives; *Show original* shows **SPF: PASS** (DMARC pass; DKIM none until step 7.3)
- [x] Outlook on phone and desktop still syncs (both OK 18 Nov)
- [x] Wix dashboard still shows the site connected (if not, follow Wix's *connect via pointing* prompts)

**Verify next day**
- [x] All of the above still OK (18 Nov 2026)

⏸

## Phase 3: Certificate and email authentication

Runbook steps 6–7.

- [x] `issue_certificate = true` in `infra/envs/shared/main.tf`, committed, and `terraform apply` finishes
- [x] ACM (us-east-1) shows the certificate **Issued** for apex, `www`, `staging` (18 Nov 2026)
- [x] SES (London) → Identities → `rajdurbar.co.uk`: DKIM **Successful**
- [x] SES custom MAIL FROM (`mail.rajdurbar.co.uk`) **Success**
- [x] SES production access requested (case 179504112000091)
- [x] SES production access **approved** (status GRANTED, checked 2 Dec 2026)
- [x] Microsoft Defender → DKIM: the two CNAME values copied into `m365_dkim_cnames`, then applied (records were live; config committed 2 Dec 2026)
- [x] M365 DKIM **enabled** in Defender; an email to Gmail shows **DKIM: PASS** (2 Dec 2026, selector1)
- [x] DMARC reports arriving at `info@` (zip attachments): Google from 19 Nov, Microsoft from 27 Nov
- [ ] After 2–4 clean weeks: `dmarc_policy = "quarantine"` applied. Date: ________

⏸

## Phase 4: Domain registration GoDaddy → Route 53 Domains

Runbook step 10. Start a few days after phase 2. Not within 30 days of the renewal date.

- [x] GoDaddy renewal date noted: 3 Sep 2027 (OK to transfer now? Y)
- [x] GoDaddy auto-renew **off** (2 Dec 2026; shows "Cancels 3 Sept 2027")
- [ ] Registrant contact details correct at GoDaddy
- [x] Route 53 → Registered domains → **Transfer in** started (keep current nameservers; privacy on; auto-renew on). 2 Dec 2026, operation 2010f9dc-42bc-4897-91ef-94efb1e358c6; registrant personal for now, change to SUNN FOODS LTD (15896793) after transfer
- [ ] IPS tag changed at GoDaddy to the tag AWS specifies
- [ ] AWS confirmation emails approved
- [ ] Transfer complete: domain listed in Route 53 → Registered domains. Date: ________
- [ ] Nameservers still the Route 53 ones; site and email still OK
- [ ] Domain removed from GoDaddy

⏸

## Phase 5: Microsoft 365 away from GoDaddy (Exchange Online Plan 1, direct)

Runbook step 11. Allow 1 quiet hour. Can be done before or after phase 4.

- [ ] Mailbox exported to `.pst` and stored safely
- [ ] Global Admin access to admin.microsoft.com obtained
- [ ] New admin on `@NETORGFT17301331.onmicrosoft.com` created, Global Administrator, MFA on
- [ ] GoDaddy federation removed from `rajdurbar.co.uk` (Microsoft's federated → managed guide)
- [ ] New password set for `info@`; it signs in at outlook.office.com
- [ ] **Exchange Online (Plan 1)** bought directly from Microsoft, 1 licence. Cost: £____/month
- [ ] Licence **assigned to `info@`**, *before* the next step
- [ ] GoDaddy removed under Settings → Partner relationships
- [ ] GoDaddy Microsoft 365 subscription **cancelled**
- [ ] Email to and from Gmail works; Outlook on the phone signs in again
- [ ] Cleanup: Skype/Teams and device-management records and `include:secureserver.net` removed from DNS module; applied; email still OK
- [ ] GoDaddy account closed (nothing left in it)

⏸

## Phase 6: Build the application

Order follows [HLD §7](hld.md#7-build-order). One PR per item.

**Infrastructure**
- [ ] `modules/api`: ECS Express Mode service, ALB, task role (IAM DB auth, SES send), log group, origin-verify secret
- [ ] `modules/web` wired to the API (`api_origin_domain`, `origin_verify_secret`)
- [ ] CloudWatch alarms: API 5xx, DB CPU/storage, emailed to you

**Website (`web/`, Astro + React)**
- [x] Project set up; fonts and styles from `docs/design/`
- [x] Home (with offers panel). Video, dish photos and review quote still to supply
- [ ] Menu (loads from `/api/public/menu`, with static fallback). Static page done (all 119 dishes); API loading comes with the API
- [ ] Book a table (1-hour notice, 30-min slots, 1–8 guests, 9+ call, email required). Page + form done and tested; needs the API to accept requests
- [x] Our story (page built; founding story, founder quote, people, promises and photos still to supply)
- [x] Find us (address, hours, last orders 30 min, parking, train, step-free and accessible toilet). Bus route numbers still to add
- [ ] Private dining and catering: "Call us" with click-to-call
- [x] Privacy notice (12-month retention, erasure requests to `info@`). Drafted; needs owner review before launch
- [ ] 404 page
- [ ] Staff sign-in, bookings (list, add, edit, confirm, decline, cancel, no-show, "large table" tag for 7–8)
- [ ] Staff content admin: menu, prices, hours, offers
- [ ] Accessibility check (WCAG 2.2 AA) and Lighthouse mobile ≥ 90

**API (`api/`, Spring Boot 4, Java 25)**
- [ ] Project set up, Flyway, `app_user` / `migrator` roles, IAM DB auth via the AWS JDBC wrapper. Done except IAM DB auth (comes with `modules/api`)
- [x] Public endpoints: menu, hours, offers, `POST /api/bookings` with every validation rule
- [x] Rate limiting + honeypot; `X-Origin-Verify` check
- [x] Staff auth: shared password (Argon2), lockout, secure session cookie, 12-hour idle timeout. Hash with `./gradlew hashStaffPassword`; stored as `STAFF_PASSWORD_HASH`
- [ ] Staff endpoints: bookings and content admin
- [ ] SES emails: received / confirmed / declined / changed
- [ ] Daily GDPR job: anonymise bookings older than 12 months; tested; logs a count
- [ ] Staff "delete guest details" action
- [ ] No guest data in logs (checked)

**CI/CD (GitHub Actions)**
- [ ] `ci.yml`: build and test web + api, `terraform plan` on pull requests
- [ ] `deploy.yml`: CI green on main → staging (tested image to ECR, ECS rollout + rollback check, S3 sync, invalidate). Terraform stays a manual, reviewed apply
- [ ] Production job behind the `production` environment approval, deploying the same image SHA

⏸

## Phase 7: Staging

- [ ] `infra/envs/staging` applied (the database starts costing from here)
- [ ] `use_custom_domain = true` in `infra/envs/staging/main.tf`, committed and applied, and `https://staging.rajdurbar.co.uk` loads
- [ ] End-to-end test: book a table → "received" email → staff confirm → "confirmed" email
- [ ] Decline, edit and cancel flows tested
- [ ] Booking rules tested: under 1 hour refused, outside hours refused, 9+ guests refused
- [ ] Staff content edit shows on the public site without a redeploy
- [ ] GDPR job tested against old test bookings
- [ ] DB admin access via Session Manager port-forward tested ([HLD §3.3](hld.md#33-how-people-connect-admin-and-debugging))
- [ ] Staging scaled down when not in use (ECS to 0, RDS stopped)

⏸

## Phase 8: Production

- [ ] `infra/envs/production` created (deletion protection on) and applied via approval
- [ ] Production deployed through the pipeline (approved in GitHub)
- [ ] Production CloudFront distribution has the `rajdurbar.co.uk` and `www` aliases
- [ ] Real menu, prices, hours and offers entered by staff
- [ ] Shared staff password set and given to staff; tablet signed in
- [ ] Test booking on production, then deleted

⏸

## Phase 9: Website cutover from Wix → AWS

Runbook step 9. Quiet time.

- [ ] `website = { mode = "cloudfront", cloudfront_domain_name = "<prod>.cloudfront.net" }` in `infra/envs/shared`, applied. Date/time: ________
- [ ] `https://rajdurbar.co.uk` shows the new site, with a padlock; `www` redirects
- [ ] Email to and from `info@` still OK
- [ ] Real booking made from a phone works end to end
- [ ] Rollback understood: set `mode = "wix"` and apply
- [ ] Wix kept for 2 weeks. Cancel-after date: ________
- [ ] Anything worth keeping exported from Wix (likely nothing)
- [ ] **Wix cancelled**
- [ ] CAA record added (`0 issue "amazon.com"`), applied

## Phase 10: After launch

- [ ] Budget alerts reviewed after the first full month. Actual cost: $____
- [ ] Staging off when not in use
- [ ] Review quote added to home page
- [ ] Bus routes added to Find us
- [ ] v2 backlog prioritised ([requirements §6](requirements.md#6-later-versions-v2))

---

## Progress log

One line per session: date, what got done, anything to pick up next time.

| Date | Done | Next / blockers |
|---|---|---|
| 14 Nov 2026 | Requirements, HLD, DNS Terraform, runbook, checklist | Review PR #3, then Phase 1 checks and Phase 2 |
| 17 Nov 2026 | Three code reviews, fixes merged (PR #3). Phase 2 steps 1–4: Wix records checked, Route 53 zone created, GoDaddy nameservers switched at 23:14 | Step 5 checks |
| 18 Nov 2026 | Step 5 checks all pass (DNS, HTTPS, email SPF/DMARC pass, Outlook phone + desktop, Wix connected). Phase 2 done. Step 6: certificate ISSUED; SES DKIM and MAIL FROM verified | Step 7: SES production access request, M365 DKIM |
| 2 Dec 2026 | SES production access confirmed granted. M365 DKIM CNAMEs recorded in config (PR #5). M365 DKIM enabled in Defender; Gmail shows DKIM pass. DMARC reports arriving | Phase 4 (check GoDaddy renewal date); from 16–30 Dec, review DMARC reports and set `dmarc_policy = "quarantine"` |
| | | |
