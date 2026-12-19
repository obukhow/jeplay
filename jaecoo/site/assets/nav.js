(function () {
  var input = document.getElementById("nav-open");
  var toggle = document.querySelector(".nav-toggle");
  if (!input || !toggle) return;

  function sync() {
    var open = input.checked;
    document.body.classList.toggle("nav-open", open);
    toggle.setAttribute("aria-expanded", open ? "true" : "false");
  }

  function close() {
    if (!input.checked) return;
    input.checked = false;
    sync();
  }

  input.addEventListener("change", sync);
  sync();

  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape") close();
  });

  document.querySelectorAll(".nav-links a").forEach(function (link) {
    link.addEventListener("click", function () {
      if (window.matchMedia("(max-width: 860px)").matches) close();
    });
  });
})();
