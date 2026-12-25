# Uses only a transient synthetic database. Never connects to a device.
$ErrorActionPreference = 'Stop'
$sqlite = (Get-Command sqlite3 -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
$feed = Get-Content -Raw 'TMessagesProj/src/main/java/org/telegram/ui/ygram/ActivityFeed.java'
$scan = [regex]::Match($feed, '(?s)queryFinalized\(\s*"([^"]+)"\s*\+\s*"([^"]+)", dialog\);')
$parent = [regex]::Match($feed, 'executeInt\(\s*"([^"]+)"')
if (!$scan.Success -or !$parent.Success) { throw 'Review the cache queries after the Java change.' }
$select = ($scan.Groups[1].Value + $scan.Groups[2].Value).Replace('?', '-100')
$lookup = $parent.Groups[1].Value.Replace('uid=?', 'uid=-100').Replace('mid=?', 'mid=7')
$fixture = @"
.bail on
CREATE TABLE messages_v2(mid INTEGER, uid INTEGER, data BLOB, read_state INTEGER, out INTEGER, mention INTEGER,
    date INTEGER, thread_reply_id INTEGER, ttl INTEGER, reply_to_message_id INTEGER DEFAULT 0, PRIMARY KEY(mid,uid));
INSERT INTO messages_v2 VALUES(7,-101,NULL,0,1,0,100,0,0,0);
INSERT INTO messages_v2 VALUES(7,-100,NULL,0,0,0,7,0,0,0);
SELECT count(*) FROM ($lookup);
UPDATE messages_v2 SET out=1 WHERE uid=-100 AND mid=7;
SELECT count(*) FROM ($lookup);
WITH RECURSIVE seq(i) AS (VALUES(8) UNION ALL SELECT i+1 FROM seq WHERE i<100)
INSERT INTO messages_v2 SELECT i,-100,NULL,0,0,0,i,42,0,0 FROM seq;
INSERT INTO messages_v2 VALUES(101,-100,NULL,0,0,1,200,0,10,0),(-1,-100,NULL,0,1,0,210,0,0,0);
SELECT count(*),min(mid),max(mid),sum(thread_reply_id=42) FROM ($select);
"@
$output = $fixture | & $sqlite ':memory:'
if ($LASTEXITCODE -ne 0 -or ($output -join ',') -ne '0,1,80|21|100|80') {
    throw "Activity cache regression ($output)"
}
'Activity SQL passed for colliding message IDs, outgoing parents, topic roots, TTL, pending messages and window size.'

# Activity must read the dialog-specific reaction state even if a cached TL payload is stale.
$reaction = [regex]::Match($feed, '"(SELECT state FROM reaction_mentions [^"]+)", dialog, m.id')
if (!$reaction.Success -or $feed.Contains('mention && m.media_unread')) { throw 'Stale Activity read-state source' }
$lookup = $reaction.Groups[1].Value.Replace('dialog_id=?','dialog_id=-100').Replace('message_id=?','message_id=7')
$fixture = @"
.bail on
CREATE TABLE reaction_mentions(message_id INTEGER, state INTEGER, dialog_id INTEGER, PRIMARY KEY(message_id,dialog_id));
INSERT INTO reaction_mentions VALUES (7,1,-101),(7,1,-100),(8,1,-100);
$lookup;
UPDATE reaction_mentions SET state=0 WHERE message_id=7 AND dialog_id=-100;
$lookup;
SELECT sum(state) FROM reaction_mentions;
"@
$output = $fixture | & $sqlite ':memory:'
if ($LASTEXITCODE -or ($output -join ',') -ne '1,0,2') { throw 'Reaction read-state collision' }
'Activity reaction SQL passed for read changes and colliding IDs.'

# The first Saved swipe uses the current account's non-stale media totals only.
$saved = Get-Content -Raw 'TMessagesProj/src/main/java/org/telegram/ui/ygram/SavedMessagesTab.java'
$cached = [regex]::Match($saved, '"(SELECT type, count FROM media_counts_v2 [^"]+)", owner\)')
if (!$cached.Success) { throw 'Check the Saved tab preview query.' }
$lookup = $cached.Groups[1].Value.Replace('?', '23')
$fixture = @"
.bail on
CREATE TABLE media_counts_v2(uid INTEGER, type INTEGER, count INTEGER, old INTEGER, PRIMARY KEY(uid,type));
INSERT INTO media_counts_v2 VALUES(24,0,17,0),(23,0,2,0),(23,1,7,1),(23,2,0,0),(23,5,1,0);
SELECT * FROM ($lookup) ORDER BY type;
"@
$output = $fixture | & $sqlite ':memory:'
if ($LASTEXITCODE -ne 0 -or ($output -join ',') -ne '0|2,2|0,5|1') {
    throw "Saved category query regression ($output)"
}
'Saved category SQL passed for account separation, invalidated totals and zero counts.'
