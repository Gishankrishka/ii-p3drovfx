"""Tests for the brand-account response parsing used by WebSession.accounts().

Mirrors the Kotlin parseAccounts logic: given an account-menu JSON payload,
extract {accounts: [{id,name,handle,photoUrl,active,authUser}...], active}.
No dependencies — pure Python stdlib.
"""

import json
import unittest


def account_node(node, auth_user, active):
    """Extract one account dict from an accountMenu node."""
    name = ""
    handle = ""
    photo_url = ""
    acct_id = ""

    def first_text(obj):
        if not obj:
            return ""
        runs = obj.get("runs")
        if runs and isinstance(runs, list) and runs:
            return runs[0].get("text", "") or ""
        text = obj.get("text")
        if text and isinstance(text, list) and text:
            return text[0] or ""
        return ""

    name = first_text(node.get("accountName")) or first_text(node.get("title"))
    handle = first_text(node.get("channelHandle")) or first_text(node.get("subtitle"))

    photo = node.get("accountPhoto") or node.get("thumbnail")
    if photo and isinstance(photo, dict):
        thumbs = photo.get("thumbnails")
        if thumbs and isinstance(thumbs, list) and thumbs:
            photo_url = thumbs[-1].get("url", "") or ""

    acct_id = node.get("browseId") or node.get("channelId") or ""

    return {
        "id": acct_id,
        "name": name,
        "handle": handle,
        "photoUrl": photo_url,
        "active": active,
        "authUser": auth_user,
    }


def parse_accounts(data):
    """Parse an accountMenu response into {accounts, active}."""
    # Navigate to the itemSectionRenderer contents array.
    tabs = (
        data.get("contents", {})
        .get("twoColumnBrowseResultsRenderer", {})
        .get("tabs", [])
    )
    if not tabs:
        raise ValueError("web_session_unavailable")
    contents = (
        tabs[0]
        .get("tabRenderer", {})
        .get("content", {})
        .get("sectionListRenderer", {})
        .get("contents", [])
    )
    if not contents:
        raise ValueError("web_session_unavailable")
    contents = contents[0].get("itemSectionRenderer", {}).get("contents", [])

    active_node = None
    for entry in contents:
        if "activeAccountHeaderRenderer" in entry:
            active_node = entry["activeAccountHeaderRenderer"]
            break
    if not active_node:
        raise ValueError("web_session_unavailable")

    active_id = active_node.get("browseId") or active_node.get("channelId") or ""

    out = [account_node(active_node, "0", True)]

    index = 1
    for entry in contents:
        node = entry.get("switchAccountItemRenderer")
        if not node:
            continue
        node_id = node.get("browseId") or node.get("channelId") or ""
        if node_id and node_id != active_id:
            out.append(account_node(node, str(index), False))
            index += 1

    return {"accounts": out, "active": active_id}


class AccountsTest(unittest.TestCase):
    def test_main_plus_two_brands(self):
        data = json.loads('''{
            "contents": {
                "twoColumnBrowseResultsRenderer": {
                    "tabs": [{
                        "tabRenderer": {
                            "content": {
                                "sectionListRenderer": {
                                    "contents": [{
                                        "itemSectionRenderer": {
                                            "contents": [
                                                {"activeAccountHeaderRenderer": {
                                                    "accountName": {"runs": [{"text": "Krish G"}]},
                                                    "channelHandle": {"runs": [{"text": "@krishg"}]},
                                                    "accountPhoto": {"thumbnails": [{"url": "https://photo/main.jpg"}]},
                                                    "browseId": "UCmainid", "channelId": "UCmainid"
                                                }},
                                                {"switchAccountItemRenderer": {
                                                    "title": {"runs": [{"text": "Brand Music"}]},
                                                    "subtitle": {"runs": [{"text": "@brandmusic"}]},
                                                    "thumbnail": {"thumbnails": [{"url": "https://photo/brand.jpg"}]},
                                                    "browseId": "UCbrandid", "channelId": "UCbrandid"
                                                }},
                                                {"switchAccountItemRenderer": {
                                                    "title": {"runs": [{"text": "Dev Brand"}]},
                                                    "subtitle": {"runs": [{"text": "@devbrand"}]},
                                                    "thumbnail": {"thumbnails": [{"url": "https://photo/dev.jpg"}]},
                                                    "browseId": "UCdevid", "channelId": "UCdevid"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        }''')
        result = parse_accounts(data)
        self.assertEqual(result["active"], "UCmainid")
        self.assertEqual(len(result["accounts"]), 3)
        self.assertEqual(result["accounts"][0]["name"], "Krish G")
        self.assertEqual(result["accounts"][0]["handle"], "@krishg")
        self.assertEqual(result["accounts"][0]["photoUrl"], "https://photo/main.jpg")
        self.assertTrue(result["accounts"][0]["active"])
        self.assertEqual(result["accounts"][0]["authUser"], "0")
        self.assertEqual(result["accounts"][1]["name"], "Brand Music")
        self.assertFalse(result["accounts"][1]["active"])
        self.assertEqual(result["accounts"][1]["authUser"], "1")
        self.assertEqual(result["accounts"][2]["authUser"], "2")

    def test_channel_id_fallback(self):
        data = json.loads('''{
            "contents": {
                "twoColumnBrowseResultsRenderer": {
                    "tabs": [{
                        "tabRenderer": {
                            "content": {
                                "sectionListRenderer": {
                                    "contents": [{
                                        "itemSectionRenderer": {
                                            "contents": [
                                                {"activeAccountHeaderRenderer": {
                                                    "accountName": {"runs": [{"text": "Krish G"}]},
                                                    "channelId": "UCchannelonly"
                                                }},
                                                {"switchAccountItemRenderer": {
                                                    "title": {"runs": [{"text": "Brand"}]},
                                                    "thumbnail": {"thumbnails": []},
                                                    "channelId": "UCbrandonly"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        }''')
        result = parse_accounts(data)
        self.assertEqual(len(result["accounts"]), 2)
        self.assertEqual(result["accounts"][0]["id"], "UCchannelonly")
        self.assertEqual(result["accounts"][1]["id"], "UCbrandonly")
        self.assertEqual(result["accounts"][1]["authUser"], "1")

    def test_skip_duplicate_active(self):
        data = json.loads('''{
            "contents": {
                "twoColumnBrowseResultsRenderer": {
                    "tabs": [{
                        "tabRenderer": {
                            "content": {
                                "sectionListRenderer": {
                                    "contents": [{
                                        "itemSectionRenderer": {
                                            "contents": [
                                                {"activeAccountHeaderRenderer": {
                                                    "accountName": {"runs": [{"text": "Krish G"}]},
                                                    "browseId": "UCmainid", "channelId": "UCmainid"
                                                }},
                                                {"switchAccountItemRenderer": {
                                                    "browseId": "UCmainid", "channelId": "UCmainid"
                                                }},
                                                {"switchAccountItemRenderer": {
                                                    "title": {"runs": [{"text": "Real Brand"}]},
                                                    "browseId": "UCbrand", "channelId": "UCbrand"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        }''')
        result = parse_accounts(data)
        self.assertEqual(len(result["accounts"]), 2)
        self.assertEqual(result["accounts"][1]["name"], "Real Brand")

    def test_empty_brands(self):
        data = json.loads('''{
            "contents": {
                "twoColumnBrowseResultsRenderer": {
                    "tabs": [{
                        "tabRenderer": {
                            "content": {
                                "sectionListRenderer": {
                                    "contents": [{
                                        "itemSectionRenderer": {
                                            "contents": [
                                                {"activeAccountHeaderRenderer": {
                                                    "accountName": {"runs": [{"text": "Krish G"}]},
                                                    "browseId": "UCmainid", "channelId": "UCmainid"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        }''')
        result = parse_accounts(data)
        self.assertEqual(len(result["accounts"]), 1)
        self.assertEqual(result["accounts"][0]["authUser"], "0")
        self.assertTrue(result["accounts"][0]["active"])

    def test_throws_without_active_account(self):
        with self.assertRaises(ValueError) as ctx:
            parse_accounts({"contents": {}})
        self.assertEqual(str(ctx.exception), "web_session_unavailable")


if __name__ == "__main__":
    unittest.main()
