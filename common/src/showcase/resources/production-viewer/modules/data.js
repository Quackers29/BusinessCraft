// Reads the embedded run data: decodes series ({c}, {r} or {v}) and answers lookups by town and key.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.data = (function () {
  /** One encoded series to a plain array of numbers and nulls, `length` long. */
  function decode(encoded, length) {
    var out = new Array(length);
    var i;
    if (!encoded) {
      for (i = 0; i < length; i++) out[i] = null;
      return out;
    }
    if ('c' in encoded) {
      for (i = 0; i < length; i++) out[i] = encoded.c;
      return out;
    }
    if (encoded.r) {
      var at = 0;
      for (var r = 0; r < encoded.r.length; r += 2) {
        for (var n = 0; n < encoded.r[r + 1]; n++) out[at++] = encoded.r[r];
      }
      for (; at < length; at++) out[at] = null;
      return out;
    }
    var values = encoded.v || [];
    for (i = 0; i < length; i++) out[i] = i < values.length ? values[i] : null;
    return out;
  }

  /** The JSON embedded in a viewer page (its <script id="sim-data">), or the text itself when it is JSON. */
  function extract(text) {
    var trimmed = text.replace(/^﻿/, '').trim();
    if (trimmed.charAt(0) === '{') return JSON.parse(trimmed);
    var match = /<script[^>]*id=["']sim-data["'][^>]*>([\s\S]*?)<\/script>/i.exec(text);
    if (!match) throw new Error('no production data in this file');
    return JSON.parse(match[1]);
  }

  function Dataset(raw, label) {
    this.raw = raw;
    this.label = label || 'A';
    this.meta = raw.meta || {};
    this.towns = raw.towns || [];
    this.resources = raw.resources || [];
    this.stats = raw.stats || [];
    this.hours = raw.hours || [];
    this.globalHours = (raw.global && raw.global.hours) || [];
    this.markers = raw.markers || [];
    this.cache = {};
    var byName = {};
    this.towns.forEach(function (town, index) {
      town.index = index;
      byName[town.name] = index;
    });
    this.townByName = byName;
  }

  /** A town's series as numbers aligned to `hours`; null when the run has no such series. */
  Dataset.prototype.series = function (townIndex, key) {
    var cacheKey = townIndex + '|' + key;
    if (cacheKey in this.cache) return this.cache[cacheKey];
    var all = this.raw.series && this.raw.series[townIndex];
    var value = all && all[key] ? decode(all[key], this.hours.length) : null;
    this.cache[cacheKey] = value;
    return value;
  };

  Dataset.prototype.globalSeries = function (key) {
    var cacheKey = 'g|' + key;
    if (cacheKey in this.cache) return this.cache[cacheKey];
    var all = this.raw.global && this.raw.global.series;
    var value = all && all[key] ? decode(all[key], this.globalHours.length) : null;
    this.cache[cacheKey] = value;
    return value;
  };

  /** Auctions of a resource per snapshot round: field listed, won, unsold or price. */
  Dataset.prototype.auctionSeries = function (resource, field) {
    var cacheKey = 'a|' + resource + '|' + field;
    if (cacheKey in this.cache) return this.cache[cacheKey];
    var all = this.raw.auctions && this.raw.auctions[resource];
    var value = all && all[field] ? decode(all[field], this.hours.length) : null;
    this.cache[cacheKey] = value;
    return value;
  };

  Dataset.prototype.hasKey = function (key) {
    var series = this.raw.series || [];
    for (var i = 0; i < series.length; i++) if (series[i][key]) return true;
    return false;
  };

  Dataset.prototype.resourceName = function (id) {
    for (var i = 0; i < this.resources.length; i++) if (this.resources[i].id === id) return this.resources[i].name;
    return id;
  };

  Dataset.prototype.stat = function (id) {
    for (var i = 0; i < this.stats.length; i++) if (this.stats[i].id === id) return this.stats[i];
    return { id: id, label: id, unit: '' };
  };

  Dataset.prototype.auctionResources = function () {
    return Object.keys(this.raw.auctions || {}).sort();
  };

  /** Biome (or kit) groups of town indices, in first-seen order. */
  Dataset.prototype.groups = function (by) {
    var groups = [];
    var at = {};
    this.towns.forEach(function (town) {
      var name = (by === 'kit' ? town.kit : town.biome) || '(none)';
      name = name.replace(/^minecraft:/, '');
      if (!(name in at)) {
        at[name] = groups.length;
        groups.push({ name: name, towns: [] });
      }
      groups[at[name]].towns.push(town.index);
    });
    return groups;
  };

  return { decode: decode, extract: extract, Dataset: Dataset };
})();
