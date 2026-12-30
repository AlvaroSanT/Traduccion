CREATE TABLE usage (
  uid TEXT NOT NULL, day TEXT NOT NULL, count INTEGER NOT NULL,
  PRIMARY KEY (uid, day)
) WITHOUT ROWID;

CREATE TABLE translations (
  source TEXT NOT NULL, target TEXT NOT NULL, text TEXT NOT NULL,
  response TEXT NOT NULL, expires_at INTEGER NOT NULL,
  PRIMARY KEY (source, target, text)
) WITHOUT ROWID;
