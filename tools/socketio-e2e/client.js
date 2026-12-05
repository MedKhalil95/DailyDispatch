const { io } = require("socket.io-client");
const [, , port, transport] = process.argv;
const socket = io(`http://127.0.0.1:${port}`, { transports: [transport], reconnection: false });
const got = [];
let connectedAt = 0;
socket.on("connect", () => { connectedAt = Date.now(); console.log(`CLIENT connected via ${socket.io.engine.transport.name}`); });
socket.on("disconnect", (r) => console.log("CLIENT disconnected:", r));
socket.on("connect_error", (e) => { console.log("CLIENT connect_error:", e.message); process.exit(2); });
for (const ev of ["task_created", "task_updated", "locations_changed"]) {
  socket.on(ev, (p) => { got.push(ev); console.log(`CLIENT got ${ev}: ${JSON.stringify(p)} (+${Date.now() - connectedAt}ms)`);
    if (got.length === 3) { console.log("CLIENT all 3 received; still connected =", socket.connected); socket.close(); setTimeout(() => process.exit(0), 300); } });
}
setTimeout(() => { console.log("CLIENT timeout; received:", got); process.exit(1); }, 14000);
