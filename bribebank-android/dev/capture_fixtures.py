#!/usr/bin/env python3
"""
Record real API responses as JSON fixtures for the Android unit tests.

Runs a full family scenario (parent + child, rewards, bounties, tickets, store, wheel,
history, notifications) against a running BribeBank API and writes one file per response
to app/src/test/resources/fixtures/. Secrets (JWTs, recovery keys, device tokens) are
replaced with placeholders.

Usage (from bribebank-android/):
    docker compose -f dev/docker-compose.yml up -d --build
    python dev/capture_fixtures.py [--base http://localhost:3040]

Each run creates a new, uniquely named family in the target database. Only point it at a
development server.
"""
import argparse
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
import uuid

OUT_DIR = os.path.join(os.path.dirname(__file__), "..", "app", "src", "test", "resources", "fixtures")
JWT_RE = re.compile(r"^eyJ[\w-]+\.[\w-]+\.[\w-]+$")
SECRET_KEYS = {"token": "<token>", "recoveryKey": "<recovery-key>", "newRecoveryKey": "<recovery-key>"}


def redact(value, key=None):
    if isinstance(value, dict):
        return {k: redact(v, k) for k, v in value.items()}
    if isinstance(value, list):
        return [redact(v) for v in value]
    if key in SECRET_KEYS and isinstance(value, str):
        return SECRET_KEYS[key]
    if isinstance(value, str) and JWT_RE.match(value):
        return "<token>"
    return value


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def call(self, method, path, body=None, token=None, headers=None, expect=None):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if token:
            req.add_header("Authorization", f"Bearer {token}")
        for k, v in (headers or {}).items():
            req.add_header(k, v)
        try:
            with urllib.request.urlopen(req, timeout=15) as resp:
                status, raw = resp.status, resp.read()
        except urllib.error.HTTPError as e:
            status, raw = e.code, e.read()
        parsed = json.loads(raw) if raw else None
        if expect is not None and status != expect:
            sys.exit(f"{method} {path} -> {status} (expected {expect}): {raw[:300]!r}")
        return status, parsed

    def upload(self, path, data, content_type, token, expect=None):
        req = urllib.request.Request(self.base + path, data=data, method="POST")
        req.add_header("Content-Type", content_type)
        req.add_header("Authorization", f"Bearer {token}")
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                status, raw = resp.status, resp.read()
        except urllib.error.HTTPError as e:
            status, raw = e.code, e.read()
        if expect is not None and status != expect:
            sys.exit(f"POST {path} -> {status} (expected {expect}): {raw[:300]!r}")
        return status, json.loads(raw)


# A 2x2 PNG, enough for the server to re-encode as a JPEG.
TINY_PNG = bytes.fromhex(
    "89504e470d0a1a0a0000000d4948445200000002000000020802000000fdd49a73"
    "0000001549444154789c63f8cfc0f09f8181e13f03c3ff0c0c00002e0605fe31b4f8a5"
    "0000000049454e44ae426082"
)


def save(name, payload):
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, f"{name}.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(redact(payload), f, indent=2, ensure_ascii=False)
        f.write("\n")
    print(f"  saved {name}.json")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="http://localhost:3040")
    args = parser.parse_args()
    api = Api(args.base)
    suffix = str(int(time.time()))[-6:]
    parent_user, child_user = f"fixparent{suffix}", f"fixchild{suffix}"
    # Throwaway passwords, random per run (never written to fixtures).
    parent_pw, child_pw = f"p-{uuid.uuid4()}", f"c-{uuid.uuid4()}"

    print(f"Capturing fixtures from {api.base} (suffix {suffix})")

    # --- Auth -----------------------------------------------------------------
    _, reg = api.call("POST", "/auth/register-parent", {
        "familyName": "Fixture Family", "displayName": "Pat Parent",
        "username": parent_user, "password": parent_pw, "timezone": "America/Edmonton",
    }, expect=200)
    save("auth_register_parent", reg)
    ptoken = reg["token"]

    _, login = api.call("POST", "/auth/login", {"username": parent_user, "password": parent_pw}, expect=200)
    save("auth_login", login)
    ptoken = login["token"]

    status, bad = api.call("POST", "/auth/login", {"username": parent_user, "password": "wrong"})
    save("error_invalid_credentials", {"status": status, "body": bad})
    status, unauth = api.call("GET", "/auth/me", token="not-a-real-token")
    save("error_invalid_token", {"status": status, "body": unauth})

    _, me = api.call("GET", "/auth/me", token=ptoken, expect=200)
    save("auth_me_parent", me)
    family_id, parent_id = me["familyId"], me["id"]

    _, code = api.call("POST", "/auth/regenerate-code", token=ptoken, expect=200)
    save("auth_regenerate_code", code)
    _, rk_status = api.call("GET", "/auth/recovery-key/status", token=ptoken, expect=200)
    save("auth_recovery_key_status", rk_status)
    _, ql = api.call("GET", "/auth/quick-login/status", token=ptoken, expect=200)
    save("auth_quick_login_status", ql)

    # --- Users ------------------------------------------------------------------
    _, created = api.call("POST", f"/families/{family_id}/users", {
        "username": child_user, "password": child_pw, "displayName": "Casey Child", "role": "CHILD",
    }, token=ptoken, expect=201)
    save("user_created", created)
    child_id = created["id"]

    _, updated = api.call("PATCH", f"/users/{child_id}", {"avatarColor": "bg-teal-400"}, token=ptoken, expect=200)
    save("user_updated", updated)
    _, users = api.call("GET", f"/families/{family_id}/users", token=ptoken, expect=200)
    save("family_users", users)

    _, child_login = api.call("POST", "/auth/login", {"username": child_user, "password": child_pw}, expect=200)
    ctoken = child_login["token"]
    _, child_me = api.call("GET", "/auth/me", token=ctoken, expect=200)
    save("auth_me_child", child_me)

    # --- Rewards ----------------------------------------------------------------
    _, reward = api.call("POST", f"/families/{family_id}/rewards", {
        "title": "Pick dinner", "emoji": "🍕", "description": "Choose tonight's dinner",
        "type": "FOOD", "themeColor": "bg-amber-100 text-amber-800 border-amber-200",
    }, token=ptoken)
    save("reward_created", reward)
    _, rewards = api.call("GET", f"/families/{family_id}/rewards", token=ptoken, expect=200)
    save("rewards", rewards)

    _, assigned = api.call("POST", f"/families/{family_id}/assigned-prizes",
                           {"templateId": reward["id"], "userId": child_id}, token=ptoken)
    save("assigned_prize_created", assigned)
    prize_id = assigned["id"]
    _, claimed = api.call("POST", f"/assigned-prizes/{prize_id}/claim", token=ctoken)
    save("assigned_prize_claimed", claimed)
    _, prizes = api.call("GET", f"/families/{family_id}/assigned-prizes", token=ptoken, expect=200)
    save("assigned_prizes", prizes)

    # --- Bounties ---------------------------------------------------------------
    recurring_body = {
        "title": "Make your bed", "emoji": "🛏️", "rewardType": "TICKETS", "rewardValue": "5",
        "isFCFS": False, "requiresPhoto": True, "themeColor": "bg-blue-100 text-blue-800 border-blue-200",
        "recurrenceEnabled": True, "recurrenceCadence": "WEEKLY",
        "recurrencePattern": "DAY_OF_WEEK", "recurrenceDayOfWeek": 1, "streakEnabled": True,
        "streakMilestones": [{"threshold": 3, "rewardType": "TICKETS", "rewardValue": "10"}],
    }
    # Server rule: recurring tasks cannot also have a deadline.
    status, rejected = api.call("POST", f"/families/{family_id}/bounties",
                                {**recurring_body, "deadlineHours": 12}, token=ptoken)
    save("error_recurring_with_deadline", {"status": status, "body": rejected})

    _, bounty = api.call("POST", f"/families/{family_id}/bounties", recurring_body, token=ptoken, expect=201)
    save("bounty_created", bounty)
    _, deadline = api.call("POST", f"/families/{family_id}/bounties", {
        "title": "Homework", "emoji": "📚", "rewardType": "CUSTOM", "rewardValue": "$2",
        "deadlineHours": 4, "requiresPhoto": True, "isFCFS": True,
    }, token=ptoken, expect=201)
    save("bounty_created_with_deadline", deadline)
    _, simple = api.call("POST", f"/families/{family_id}/bounties", {
        "title": "Take out trash", "emoji": "🗑️", "rewardType": "CUSTOM", "rewardValue": "Extra screen time",
    }, token=ptoken, expect=201)
    _, bounties = api.call("GET", f"/families/{family_id}/bounties", token=ptoken, expect=200)
    save("bounties", bounties)

    _, ba = api.call("POST", f"/families/{family_id}/bounty-assignments",
                     {"bountyId": simple["id"], "userId": child_id}, token=ptoken)
    save("bounty_assignment_created", ba)
    _, accepted = api.call("POST", f"/bounty-assignments/{ba['id']}/accept", token=ctoken)
    save("bounty_assignment_accepted", accepted)
    _, completed = api.call("POST", f"/bounty-assignments/{ba['id']}/complete", {}, token=ctoken)
    save("bounty_assignment_completed", completed)
    _, denied = api.call("POST", f"/bounty-assignments/{ba['id']}/deny", {
        "denialReason": "LOW_EFFORT", "denialNotes": "Bag still in the kitchen", "allowResubmit": True,
    }, token=ptoken)
    save("bounty_assignment_denied", denied)
    _, rba = api.call("POST", f"/families/{family_id}/bounty-assignments",
                      {"bountyId": bounty["id"], "userId": child_id}, token=ptoken)
    save("bounty_assignment_recurring_created", rba)
    _, dba = api.call("POST", f"/families/{family_id}/bounty-assignments",
                      {"bountyId": deadline["id"], "userId": child_id}, token=ptoken)
    _, dl_accepted = api.call("POST", f"/bounty-assignments/{dba['id']}/accept",
                              token=ctoken)
    save("bounty_assignment_deadline_accepted", dl_accepted)
    _, assignments = api.call("GET", f"/families/{family_id}/bounty-assignments", token=ptoken, expect=200)
    save("bounty_assignments", assignments)

    # --- Tickets / store / wheel ---------------------------------------------------
    _, given = api.call("POST", f"/users/{child_id}/tickets", {"amount": 50}, token=ptoken, expect=200)
    save("tickets_given", given)
    _, balance = api.call("GET", f"/users/{child_id}/tickets", token=ctoken, expect=200)
    save("ticket_balance", balance)

    _, item = api.call("POST", f"/families/{family_id}/store-items", {
        "title": "Lego set", "cost": 20, "productUrl": "https://example.com/lego",
        "description": "Small Lego set", "notifyUserIds": [child_id],
    }, token=ptoken, expect=201)
    save("store_item_created", item)
    _, items = api.call("GET", f"/families/{family_id}/store-items", token=ctoken, expect=200)
    save("store_items", items)
    _, purchase = api.call("POST", f"/store-items/{item['id']}/purchase", {"userId": child_id}, token=ctoken, expect=200)
    save("store_purchase", purchase)

    _, segments = api.call("GET", f"/families/{family_id}/wheel-segments", token=ctoken, expect=200)
    save("wheel_segments", segments)
    _, wconfig = api.call("GET", f"/families/{family_id}/wheel-config", token=ctoken, expect=200)
    save("wheel_config", wconfig)
    _, wupdate = api.call("PUT", f"/families/{family_id}/wheel-segments", {
        "segments": [
            {"label": "Ice cream", "color": "#F59E0B", "prob": 0.3},
            {"label": "Try again", "color": "#6B7280", "prob": 0.7},
        ],
        "spinCost": 2,
    }, token=ptoken, expect=200)
    save("wheel_segments_updated", wupdate)
    _, spin = api.call("POST", f"/families/{family_id}/wheel-segments/spin", {"userId": child_id}, token=ctoken, expect=200)
    save("wheel_spin", spin)
    _, rate = api.call("PUT", f"/families/{family_id}/ticket-conversion-rate", {"conversionRate": 12}, token=ptoken, expect=200)
    save("ticket_conversion_rate", rate)
    _, tz = api.call("PUT", f"/families/{family_id}/timezone", {"timezone": "America/Edmonton"}, token=ptoken, expect=200)
    save("family_timezone", tz)

    # --- Activity ------------------------------------------------------------------
    _, history = api.call("GET", f"/families/{family_id}/history", token=ptoken, expect=200)
    save("history", history)
    _, notifications = api.call("GET", f"/users/{child_id}/notifications", token=ctoken, expect=200)
    save("notifications", notifications)
    if notifications:
        _, read = api.call("POST", f"/notifications/{notifications[0]['id']}/read", token=ctoken, expect=200)
        save("notification_read", read)

    # --- App 2.0 (mobile-shaped) -------------------------------------------------------
    _, avatar_upload = api.upload("/media?kind=AVATAR", TINY_PNG, "image/png", ctoken, expect=201)
    save("media_upload", avatar_upload)
    api.call("PATCH", f"/users/{child_id}", {"avatarUrl": avatar_upload["url"]}, token=ctoken, expect=200)
    _, photo = api.upload("/media?kind=TASK_PHOTO", TINY_PNG, "image/png", ctoken, expect=201)
    api.call("POST", f"/bounty-assignments/{dba['id']}/complete", {"photoUrl": photo["url"]}, token=ctoken, expect=200)

    _, goal_item = api.call("POST", f"/families/{family_id}/store-items", {
        "title": "Headphones", "cost": 120, "description": "Wireless headphones",
    }, token=ptoken, expect=201)
    _, goal = api.call("PUT", f"/users/{child_id}/goal", {"storeItemId": goal_item["id"]}, token=ctoken, expect=200)
    save("goal_set", goal)
    _, prefs = api.call("PATCH", "/me/preferences", {"theme": "MATCHA", "celebrations": False}, token=ctoken, expect=200)
    save("preferences", prefs)
    _, child_me2 = api.call("GET", "/auth/me", token=ctoken, expect=200)
    save("auth_me_child_v2", child_me2)

    _, home_child = api.call("GET", "/me/home", token=ctoken, expect=200)
    save("home_child", home_child)
    _, home_parent = api.call("GET", "/me/home", token=ptoken, expect=200)
    save("home_parent", home_parent)
    _, week = api.call("GET", f"/users/{child_id}/week", token=ctoken, expect=200)
    save("week", week)
    _, inbox = api.call("GET", f"/families/{family_id}/inbox", token=ptoken, expect=200)
    save("inbox", inbox)
    _, all_notifications = api.call("GET", f"/users/{child_id}/notifications?include=read", token=ctoken, expect=200)
    save("notifications_all", all_notifications)
    status, fcm = api.call("POST", "/push/fcm/register",
                           {"token": f"fixture-fcm-token-{uuid.uuid4()}", "deviceName": "Fixture phone"}, token=ctoken)
    save("fcm_register", {"status": status, "body": {"id": "<id>"} if fcm else fcm})

    # --- Templates -----------------------------------------------------------------
    _, export_rewards = api.call("GET", "/templates/export?type=rewards", token=ptoken, expect=200)
    save("templates_export_rewards", export_rewards)
    _, export_bounties = api.call("GET", "/templates/export?type=bounties", token=ptoken, expect=200)
    save("templates_export_bounties", export_bounties)
    _, imported = api.call("POST", "/templates/import", export_rewards, token=ptoken)
    save("templates_import_result", imported)

    print("Done.")


if __name__ == "__main__":
    main()
