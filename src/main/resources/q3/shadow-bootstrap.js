(() => {

const closedRoots = new WeakMap();

const originalAttachShadow =
Element.prototype.attachShadow;

Element.prototype.attachShadow = function (options) {

const root = originalAttachShadow.call(
this, options
);

if (options.mode === "closed") {

closedRoots.set(this, root);
}

return root;
};

Object.defineProperty(
window,
"__testGetClosedRoot",
{
value: host => closedRoots.get(host) || null,
writable: false
}
);

})();