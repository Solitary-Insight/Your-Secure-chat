const httpCodes = require("./httpCodes");

// Map SQLite errors to HTTP codes
function mapSQLiteError(err) {
  if (!err) return null;

  switch (err.code) {
    case "SQLITE_CONSTRAINT":
      return { status: httpCodes.CONFLICT, message: "Username already exists" };
    case "SQLITE_ERROR":
      return { status: httpCodes.BAD_REQUEST, message: "Bad SQL syntax" };
    default:
      return { status: httpCodes.INTERNAL_ERROR, message: "Database error" };
  }
}

function handleError(res, err, fallbackMessage = "Internal server error") {
  const mapped = mapSQLiteError(err);
  if (mapped) {
    return res.status(mapped.status.code).json({ error: mapped.message });
  }
  return res
    .status(httpCodes.INTERNAL_ERROR.code)
    .json({ error: fallbackMessage });
}

module.exports = { handleError };
