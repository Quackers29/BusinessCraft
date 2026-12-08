// The viewer's state, with change notifications.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.Store = (function () {
  function Store(initial) {
    this.state = initial;
    this.listeners = [];
  }

  Store.prototype.get = function () {
    return this.state;
  };

  /** Merges `patch` into the state and tells listeners which keys changed. */
  Store.prototype.set = function (patch) {
    var changed = [];
    for (var key in patch) {
      if (Object.prototype.hasOwnProperty.call(patch, key) && this.state[key] !== patch[key]) {
        this.state[key] = patch[key];
        changed.push(key);
      }
    }
    if (changed.length) this.listeners.forEach(function (listener) { listener(changed); });
  };

  Store.prototype.subscribe = function (listener) {
    this.listeners.push(listener);
  };

  return Store;
})();
