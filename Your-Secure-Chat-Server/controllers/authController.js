const bcrypt = require("bcrypt");
const jwt = require("jsonwebtoken");
const db = require("../config/db");
const httpCodes = require("../utils/httpCodes");
const { handleError } = require("../utils/errorHandler");
const { use } = require("../routes/authRoutes");

const SECRET_KEY = "super_secret_key"; // Change in production

// Register
async function register(req, res) {
  const { username, email, password } = req.body;
  console.log("reg")
  if (!username || !password) {
    return res
      .status(httpCodes.BAD_REQUEST.code)
      .json({ error: "Username and password required" });
  }

  try {
    const hashedPassword = await bcrypt.hash(password, 10);
    db.run(
      "INSERT INTO users (username, email, password) VALUES (?, ?, ?)",
      [username, email || null, hashedPassword],
      function (err) {
        if (err) return handleError(res, err);
        res.status(httpCodes.CREATED.code).json({
          message: "User registered successfully",
          userId: this.lastID
        });
      }
    );
  } catch (err) {
    handleError(res, err);
  }
}

// Login
function login(req, res) {
  const { username, password } = req.body;
  console.log("login",username,password)

  if (!username || !password) {
    return res
      .status(httpCodes.BAD_REQUEST.code)
      .json({ error: "Username and password required" });
  }

  db.get("SELECT * FROM users WHERE username = ?", [username], async (err, user) => {
    if(!user){
      return res
      .status(httpCodes.NOT_FOUND.code)
      .json({ error: "Not Found" });
    }
    if (err ) {
      return res
        .status(httpCodes.UNAUTHORIZED.code)
        .json({ error: "Invalid credentials" });
    }

    const valid = await bcrypt.compare(password, user.password);
    if (!valid) {
      return res
        .status(httpCodes.UNAUTHORIZED.code)
        .json({ error: "Invalid credentials" });
    }

    const token = jwt.sign({ id: user.id, username: user.username }, SECRET_KEY, {
      expiresIn: "1h"
    });

    res.status(httpCodes.OK.code).json({
      message: "Login successful",
      token
    });
  });
}

// Profile
function profile(req, res) {
  const { username } = req.body;

  if (!username) {
    return res
      .status(httpCodes.BAD_REQUEST.code)
      .json({ error: "Username required" });
  }

  db.get(
    "SELECT id, username, email FROM users WHERE username = ?",
    [username],
    (err, user) => {
      if (err) {
        return res
          .status(httpCodes.INTERNAL_ERROR.code)
          .json({ error: "Database error", details: err.message });
      }
      if (!user) {
        return res
          .status(httpCodes.NOT_FOUND.code)
          .json({ error: "User not found" });
      }

      res.status(httpCodes.OK.code).json({
        success: true,
        user,
      });
    }
  );
}
async function users(req, res) {
  try {
    db.all("SELECT * FROM users", (err, rows) => {
      if (err) {
        return res
          .status(httpCodes.INTERNAL_ERROR.code)
          .send(err.message);
      }
      return res
        .status(httpCodes.OK.code)
        .json({ users: rows });
    });
  } catch (error) {
    res.status(httpCodes.INTERNAL_ERROR.code).send(error.message);
  }
}

module.exports = { register, login, profile,users };
