
const express = require('express');
const sqlite3 = require('sqlite3').verbose();
const bodyParser = require('body-parser');
const cors = require('cors');

const app = express();
const PORT = 3000;

app.use(cors());
app.use(bodyParser.json());

// ---------- Database Setup ----------
const db = new sqlite3.Database('./bindings.db');

// Create table with both sim_hash (operator hash) AND mobile_number (OTP verified)
db.run(`CREATE TABLE IF NOT EXISTS user_bindings (
    user_id TEXT PRIMARY KEY,
    device_hash TEXT NOT NULL,
    sim_hash TEXT NOT NULL,          -- operator-based hash (extra check)
    mobile_number TEXT NOT NULL,     -- verified via OTP (primary SIM binding)
    sim_operator TEXT,
    bound_at INTEGER
)`);

// In‑memory OTP storage (for demo – use Redis in production)
const otpStore = new Map();

// ---------- Helper Functions ----------
function saveBinding(userId, deviceHash, simHash, mobileNumber, simOperator, callback) {
    const boundAt = Date.now();
    db.run(`INSERT OR REPLACE INTO user_bindings
            (user_id, device_hash, sim_hash, mobile_number, sim_operator, bound_at)
            VALUES (?, ?, ?, ?, ?, ?)`,
            [userId, deviceHash, simHash, mobileNumber, simOperator, boundAt],
            callback);
}

function getBinding(userId, callback) {
    db.get(`SELECT * FROM user_bindings WHERE user_id = ?`, [userId], callback);
}

// ---------- OTP Endpoints (mock, but stores real OTP) ----------
app.post('/api/send-otp', (req, res) => {
    const { phoneNumber } = req.body;
    // Generate a 6‑digit OTP (for demo, you can also always use 123456)
    const otp = Math.floor(100000 + Math.random() * 900000).toString();
    // Store with 5 minutes expiry
    otpStore.set(phoneNumber, { otp, expires: Date.now() + 5 * 60 * 1000 });
    console.log(`📲 OTP sent to ${phoneNumber}: ${otp}`);   // for debugging
    // In a real app, you would send this via SMS (Twilio, etc.)
    res.json({ success: true, message: 'OTP sent', otp: otp }); // include for demo auto‑fill
});

app.post('/api/verify-otp', (req, res) => {
    const { phoneNumber, otp } = req.body;
    const record = otpStore.get(phoneNumber);
    if (record && record.otp === otp && Date.now() < record.expires) {
        otpStore.delete(phoneNumber);
        res.json({ success: true, message: 'OTP verified' });
    } else {
        res.status(400).json({ success: false, message: 'Invalid or expired OTP' });
    }
});

// ---------- Binding & Login Endpoints ----------
// Register / update binding (now includes mobile_number)
app.post('/api/register-binding', (req, res) => {
    const { userId, deviceHash, simHash, mobileNumber, simOperator } = req.body;
    if (!userId || !deviceHash || !simHash || !mobileNumber) {
        return res.status(400).json({ success: false, message: 'Missing required fields' });
    }
    saveBinding(userId, deviceHash, simHash, mobileNumber, simOperator, (err) => {
        if (err) return res.status(500).json({ success: false, message: err.message });
        res.json({ success: true, message: 'Binding saved' });
    });
});

// Legacy verify-binding (uses only sim_hash)
app.post('/api/verify-binding', (req, res) => {
    const { userId, deviceHash, simHash } = req.body;
    getBinding(userId, (err, row) => {
        if (err) return res.status(500).json({ success: false, message: err.message });
        if (!row) return res.json({ success: true, needsRegistration: true, message: 'No binding' });
        const deviceMatch = (row.device_hash === deviceHash);
        const simMatch = (row.sim_hash === simHash);
        res.json({
            success: true,
            verified: deviceMatch && simMatch,
            deviceMismatch: !deviceMatch,
            simMismatch: !simMatch,
            needsRegistration: false,
            message: (deviceMatch && simMatch) ? 'Verified' : 'Mismatch'
        });
    });
});

// New login verification (checks OTP + device + mobile_number + sim_hash)
app.post('/api/verify-login', (req, res) => {
    const { userId, deviceHash, mobileNumber, simHash, otp, simOperator } = req.body;

    // 1. Verify OTP
    const record = otpStore.get(mobileNumber);
    if (!record || record.otp !== otp || Date.now() > record.expires) {
        return res.status(400).json({ success: false, message: 'Invalid or expired OTP' });
    }
    otpStore.delete(mobileNumber);   // OTP used

    // 2. Check binding
    getBinding(userId, (err, row) => {
        if (err) return res.status(500).json({ success: false, message: err.message });
        if (!row) {
            // No binding yet – first time user
            return res.json({
                success: true,
                isRegistered: false,
                deviceMatch: false,
                simMatch: false,
                mobileMatch: false,
                simHashMatch: false
            });
        }
        const deviceMatch = (row.device_hash === deviceHash);
        const mobileMatch = (row.mobile_number === mobileNumber);
        const simHashMatch = (row.sim_hash === simHash);
        // You can define simMatch policy: either both mobile and hash match, or just mobile
        const simMatch = mobileMatch && simHashMatch;   // strict
        res.json({
            success: true,
            isRegistered: true,
            deviceMatch: deviceMatch,
            simMatch: simMatch,
            mobileMatch: mobileMatch,
            simHashMatch: simHashMatch
        });
    });
});

// Admin: view all bindings
app.get('/api/admin/bindings', (req, res) => {
    db.all(`SELECT * FROM user_bindings`, [], (err, rows) => {
        if (err) return res.status(500).json({ error: err.message });
        res.json(rows);
    });
});

// Delete binding (optional)
app.delete('/api/delete-binding', (req, res) => {
    const { userId } = req.body;
    db.run(`DELETE FROM user_bindings WHERE user_id = ?`, [userId], function(err) {
        if (err) return res.status(500).json({ success: false, message: err.message });
        res.json({ success: true, message: 'Binding deleted' });
    });
});

// Start server
app.listen(PORT, () => {
    console.log(`🚀 Backend running at http://localhost:${PORT}`);
});

//const express = require('express');
//const sqlite3 = require('sqlite3').verbose();
//const bodyParser = require('body-parser');
//const cors = require('cors');
//
//const app = express();
//const PORT = 3000;
//
//app.use(cors());
//app.use(bodyParser.json());
//
//// Database
//const db = new sqlite3.Database('./bindings.db');
//db.run(`CREATE TABLE IF NOT EXISTS user_bindings (
//  user_id TEXT PRIMARY KEY,
//  device_hash TEXT NOT NULL,
//  sim_hash TEXT NOT NULL,
//  sim_operator TEXT,
//  phone_number TEXT,
//  bound_at INTEGER
//)`);
//
//db.run(`CREATE TABLE IF NOT EXISTS user_bindings (
//    user_id TEXT PRIMARY KEY,
//    device_hash TEXT NOT NULL,
//    sim_hash TEXT,                    -- kept for extra operator check
//    mobile_number TEXT NOT NULL,      -- new: verified via OTP
//    sim_operator TEXT,
//    bound_at INTEGER
//)`);
//
//// Helper
//function saveBinding(userId, deviceHash, simHash, simOperator, phoneNumber, callback) {
//  const boundAt = Date.now();
//  db.run(`INSERT OR REPLACE INTO user_bindings (user_id, device_hash, sim_hash, sim_operator, phone_number, bound_at)
//          VALUES (?, ?, ?, ?, ?, ?)`,
//          [userId, deviceHash, simHash, simOperator, phoneNumber, boundAt], callback);
//}
//
//function getBinding(userId, callback) {
//  db.get(`SELECT * FROM user_bindings WHERE user_id = ?`, [userId], callback);
//}
//
//// API endpoints
//app.post('/api/send-otp', (req, res) => {
//  const { phoneNumber } = req.body;
//  console.log(`📲 OTP sent to ${phoneNumber} (mock: 123456)`);
//  res.json({ success: true, message: 'OTP sent', otp: '123456' });
//});
//
//app.post('/api/verify-otp', (req, res) => {
//  const { otp } = req.body;
//  if (otp === '123456') {
//    res.json({ success: true, message: 'OTP verified' });
//  } else {
//    res.status(400).json({ success: false, message: 'Invalid OTP' });
//  }
//});
//
//app.post('/api/register-binding', (req, res) => {
//  const { userId, deviceHash, simHash, simOperator, phoneNumber } = req.body;
//  if (!userId || !deviceHash || !simHash) {
//    return res.status(400).json({ success: false, message: 'Missing fields' });
//  }
//  saveBinding(userId, deviceHash, simHash, simOperator, phoneNumber, (err) => {
//    if (err) return res.status(500).json({ success: false, message: err.message });
//    res.json({ success: true, message: 'Binding saved' });
//  });
//});
//
//app.post('/api/verify-binding', (req, res) => {
//  const { userId, deviceHash, simHash } = req.body;
//  getBinding(userId, (err, row) => {
//    if (err) return res.status(500).json({ success: false, message: err.message });
//    if (!row) return res.json({ success: true, needsRegistration: true, message: 'No binding' });
//    const deviceMatch = row.device_hash === deviceHash;
//    const simMatch = row.sim_hash === simHash;
//    res.json({
//      success: true,
//      verified: deviceMatch && simMatch,
//      deviceMismatch: !deviceMatch,
//      simMismatch: !simMatch,
//      needsRegistration: false,
//      message: (deviceMatch && simMatch) ? 'Verified' : 'Mismatch'
//    });
//  });
//});
//
//app.delete('/api/delete-binding', (req, res) => {
//  const { userId } = req.body;
//  db.run(`DELETE FROM user_bindings WHERE user_id = ?`, [userId], function(err) {
//    if (err) return res.status(500).json({ success: false, message: err.message });
//    res.json({ success: true, message: 'Binding deleted' });
//  });
//});
//
//// Admin endpoint - view all bindings (GET, for demo only)
//app.get('/api/admin/bindings', (req, res) => {
//  db.all(`SELECT * FROM user_bindings`, [], (err, rows) => {
//    if (err) {
//      res.status(500).json({ error: err.message });
//      return;
//    }
//    res.json(rows);
//  });
//});
//
//app.listen(PORT, () => {
//  console.log(`🚀 Backend running at http://localhost:${PORT}`);
//});