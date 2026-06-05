const express = require("express");
const { register, login, profile, users } = require("../controllers/authController");

const router = express.Router();

router.post("/register", register);
router.post("/login", login);
router.post("/profile", profile);
router.get("/users", users);

module.exports = router;
