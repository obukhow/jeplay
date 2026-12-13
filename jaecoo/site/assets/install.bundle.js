var __defProp = Object.defineProperty;
var __export = (target, all) => {
  for (var name in all)
    __defProp(target, name, { get: all[name], enumerable: true });
};

// node_modules/@yume-chan/async/esm/promise-resolver.js
var PromiseResolver = class {
  #promise;
  get promise() {
    return this.#promise;
  }
  #resolve;
  #reject;
  #state = "running";
  get state() {
    return this.#state;
  }
  constructor() {
    this.#promise = new Promise((resolve, reject) => {
      this.#resolve = resolve;
      this.#reject = reject;
    });
  }
  resolve = (value) => {
    this.#resolve(value);
    this.#state = "resolved";
  };
  reject = (reason) => {
    this.#reject(reason);
    this.#state = "rejected";
  };
};

// node_modules/@yume-chan/async/esm/async-operation-manager.js
var AsyncOperationManager = class {
  nextId;
  pendingResolvers = /* @__PURE__ */ new Map();
  constructor(startId = 0) {
    this.nextId = startId;
  }
  add() {
    const id = this.nextId++;
    const resolver = new PromiseResolver();
    this.pendingResolvers.set(id, resolver);
    return [id, resolver.promise];
  }
  getResolver(id) {
    if (!this.pendingResolvers.has(id)) {
      return null;
    }
    const resolver = this.pendingResolvers.get(id);
    this.pendingResolvers.delete(id);
    return resolver;
  }
  resolve(id, result) {
    const resolver = this.getResolver(id);
    if (resolver !== null) {
      resolver.resolve(result);
      return true;
    }
    return false;
  }
  reject(id, reason) {
    const resolver = this.getResolver(id);
    if (resolver !== null) {
      resolver.reject(reason);
      return true;
    }
    return false;
  }
};

// node_modules/@yume-chan/async/esm/delay.js
function delay(time) {
  return new Promise((resolve) => {
    globalThis.setTimeout(() => resolve(), time);
  });
}

// node_modules/@yume-chan/async/esm/maybe-promise.js
function isPromiseLike(value) {
  return typeof value === "object" && value !== null && "then" in value;
}

// node_modules/@yume-chan/struct/esm/bipedal.js
function advance(iterator, next) {
  while (true) {
    const { done, value } = iterator.next(next);
    if (done) {
      return value;
    }
    if (isPromiseLike(value)) {
      return value.then((value2) => advance(iterator, { resolved: value2 }), (error) => advance(iterator, { error }));
    }
    next = value;
  }
}
function bipedal(fn) {
  return function(...args) {
    const iterator = fn.call(this, function* (value) {
      if (isPromiseLike(value)) {
        const result = yield value;
        if ("resolved" in result) {
          return result.resolved;
        } else {
          throw result.error;
        }
      }
      return value;
    }, ...args);
    return advance(iterator, void 0);
  };
}

// node_modules/@yume-chan/struct/esm/buffer.js
var EmptyUint8Array = new Uint8Array(0);
var buffer = function(lengthOrField, converter) {
  if (typeof lengthOrField === "number") {
    if (converter) {
      if (lengthOrField === 0) {
        return {
          size: 0,
          serialize: () => {
          },
          deserialize: () => converter.convert(EmptyUint8Array)
        };
      }
      return {
        size: lengthOrField,
        serialize: (value, { buffer: buffer2, index }) => {
          buffer2.set(converter.back(value).slice(0, lengthOrField), index);
        },
        deserialize: bipedal(function* (then, { reader }) {
          const array = yield* then(reader.readExactly(lengthOrField));
          return converter.convert(array);
        })
      };
    }
    if (lengthOrField === 0) {
      return {
        size: 0,
        serialize: () => {
        },
        deserialize: () => EmptyUint8Array
      };
    }
    return {
      size: lengthOrField,
      serialize: (value, { buffer: buffer2, index }) => {
        buffer2.set(value.slice(0, lengthOrField), index);
      },
      deserialize: ({ reader }) => reader.readExactly(lengthOrField)
    };
  }
  if ((typeof lengthOrField === "object" || typeof lengthOrField === "function") && "serialize" in lengthOrField) {
    if (converter) {
      return {
        size: 0,
        dynamicSize(value) {
          const array = converter.back(value);
          const lengthFieldSize = lengthOrField.dynamicSize?.(array.length) ?? lengthOrField.size;
          return lengthFieldSize + array.length;
        },
        serialize(value, context) {
          const array = converter.back(value);
          const lengthFieldSize = lengthOrField.dynamicSize?.(array.length) ?? lengthOrField.size;
          lengthOrField.serialize(array.length, context);
          context.buffer.set(array, context.index + lengthFieldSize);
        },
        deserialize: bipedal(function* (then, context) {
          const length = yield* then(lengthOrField.deserialize(context));
          const array = yield* then(context.reader.readExactly(length));
          return converter.convert(array);
        })
      };
    }
    return {
      size: 0,
      dynamicSize(value) {
        const lengthFieldSize = lengthOrField.dynamicSize?.(value.length) ?? lengthOrField.size;
        return lengthFieldSize + value.length;
      },
      serialize(value, context) {
        const lengthFieldSize = lengthOrField.dynamicSize?.(value.length) ?? lengthOrField.size;
        lengthOrField.serialize(value.length, context);
        context.buffer.set(value, context.index + lengthFieldSize);
      },
      deserialize: bipedal(function* (then, context) {
        const length = yield* then(lengthOrField.deserialize(context));
        return context.reader.readExactly(length);
      })
    };
  }
  if (typeof lengthOrField === "string") {
    if (converter) {
      return {
        size: 0,
        preSerialize: (value, runtimeStruct) => {
          runtimeStruct[lengthOrField] = converter.back(value).length;
        },
        dynamicSize: (value) => {
          return converter.back(value).length;
        },
        serialize: (value, { buffer: buffer2, index }) => {
          buffer2.set(converter.back(value), index);
        },
        deserialize: bipedal(function* (then, { reader, runtimeStruct }) {
          const length = runtimeStruct[lengthOrField];
          if (length === 0) {
            return converter.convert(EmptyUint8Array);
          }
          const value = yield* then(reader.readExactly(length));
          return converter.convert(value);
        })
      };
    }
    return {
      size: 0,
      preSerialize: (value, runtimeStruct) => {
        runtimeStruct[lengthOrField] = value.length;
      },
      dynamicSize: (value) => {
        return value.length;
      },
      serialize: (value, { buffer: buffer2, index }) => {
        buffer2.set(value, index);
      },
      deserialize: ({ reader, runtimeStruct }) => {
        const length = runtimeStruct[lengthOrField];
        if (length === 0) {
          return EmptyUint8Array;
        }
        return reader.readExactly(length);
      }
    };
  }
  if (converter) {
    return {
      size: 0,
      preSerialize: (value, runtimeStruct) => {
        const length = converter.back(value).length;
        runtimeStruct[lengthOrField.field] = lengthOrField.back(length);
      },
      dynamicSize: (value) => {
        return converter.back(value).length;
      },
      serialize: (value, { buffer: buffer2, index }) => {
        buffer2.set(converter.back(value), index);
      },
      deserialize: bipedal(function* (then, { reader, runtimeStruct }) {
        const rawLength = runtimeStruct[lengthOrField.field];
        const length = lengthOrField.convert(rawLength);
        if (length === 0) {
          return converter.convert(EmptyUint8Array);
        }
        const value = yield* then(reader.readExactly(length));
        return converter.convert(value);
      })
    };
  }
  return {
    size: 0,
    preSerialize: (value, runtimeStruct) => {
      runtimeStruct[lengthOrField.field] = lengthOrField.back(value.length);
    },
    dynamicSize: (value) => {
      return value.length;
    },
    serialize: (value, { buffer: buffer2, index }) => {
      buffer2.set(value, index);
    },
    deserialize: ({ reader, runtimeStruct }) => {
      const rawLength = runtimeStruct[lengthOrField.field];
      const length = lengthOrField.convert(rawLength);
      if (length === 0) {
        return EmptyUint8Array;
      }
      return reader.readExactly(length);
    }
  };
};

// node_modules/@yume-chan/no-data-view/esm/int16.js
function getInt16(buffer2, offset, littleEndian) {
  return littleEndian ? (buffer2[offset] | buffer2[offset + 1] << 8) << 16 >> 16 : (buffer2[offset] << 8 | buffer2[offset + 1]) << 16 >> 16;
}
function setInt16(buffer2, offset, value, littleEndian) {
  if (littleEndian) {
    buffer2[offset] = value;
    buffer2[offset + 1] = value >> 8;
  } else {
    buffer2[offset] = value >> 8;
    buffer2[offset + 1] = value;
  }
}

// node_modules/@yume-chan/no-data-view/esm/int32.js
function getInt32(buffer2, offset, littleEndian) {
  return littleEndian ? buffer2[offset] | buffer2[offset + 1] << 8 | buffer2[offset + 2] << 16 | buffer2[offset + 3] << 24 : buffer2[offset] << 24 | buffer2[offset + 1] << 16 | buffer2[offset + 2] << 8 | buffer2[offset + 3];
}
function setInt32(buffer2, offset, value, littleEndian) {
  if (littleEndian) {
    buffer2[offset] = value;
    buffer2[offset + 1] = value >> 8;
    buffer2[offset + 2] = value >> 16;
    buffer2[offset + 3] = value >> 24;
  } else {
    buffer2[offset] = value >> 24;
    buffer2[offset + 1] = value >> 16;
    buffer2[offset + 2] = value >> 8;
    buffer2[offset + 3] = value;
  }
}

// node_modules/@yume-chan/no-data-view/esm/int64.js
function getInt64(buffer2, offset, littleEndian) {
  return littleEndian ? BigInt(buffer2[offset]) | BigInt(buffer2[offset + 1]) << 8n | BigInt(buffer2[offset + 2]) << 16n | BigInt(buffer2[offset + 3]) << 24n | BigInt(buffer2[offset + 4]) << 32n | BigInt(buffer2[offset + 5]) << 40n | BigInt(buffer2[offset + 6]) << 48n | BigInt(buffer2[offset + 7] << 24) << 32n : BigInt(buffer2[offset] << 24) << 32n | BigInt(buffer2[offset + 1]) << 48n | BigInt(buffer2[offset + 2]) << 40n | BigInt(buffer2[offset + 3]) << 32n | BigInt(buffer2[offset + 4]) << 24n | BigInt(buffer2[offset + 5]) << 16n | BigInt(buffer2[offset + 6]) << 8n | BigInt(buffer2[offset + 7]);
}
function setInt64LittleEndian(buffer2, offset, value) {
  buffer2[offset] = Number(value & 0xffn);
  buffer2[offset + 1] = Number(value >> 8n & 0xffn);
  buffer2[offset + 2] = Number(value >> 16n & 0xffn);
  buffer2[offset + 3] = Number(value >> 24n & 0xffn);
  buffer2[offset + 4] = Number(value >> 32n & 0xffn);
  buffer2[offset + 5] = Number(value >> 40n & 0xffn);
  buffer2[offset + 6] = Number(value >> 48n & 0xffn);
  buffer2[offset + 7] = Number(value >> 56n & 0xffn);
}
function setInt64BigEndian(buffer2, offset, value) {
  buffer2[offset] = Number(value >> 56n & 0xffn);
  buffer2[offset + 1] = Number(value >> 48n & 0xffn);
  buffer2[offset + 2] = Number(value >> 40n & 0xffn);
  buffer2[offset + 3] = Number(value >> 32n & 0xffn);
  buffer2[offset + 4] = Number(value >> 24n & 0xffn);
  buffer2[offset + 5] = Number(value >> 16n & 0xffn);
  buffer2[offset + 6] = Number(value >> 8n & 0xffn);
  buffer2[offset + 7] = Number(value & 0xffn);
}
function setInt64(buffer2, offset, value, littleEndian) {
  if (littleEndian) {
    buffer2[offset] = Number(value & 0xffn);
    buffer2[offset + 1] = Number(value >> 8n & 0xffn);
    buffer2[offset + 2] = Number(value >> 16n & 0xffn);
    buffer2[offset + 3] = Number(value >> 24n & 0xffn);
    buffer2[offset + 4] = Number(value >> 32n & 0xffn);
    buffer2[offset + 5] = Number(value >> 40n & 0xffn);
    buffer2[offset + 6] = Number(value >> 48n & 0xffn);
    buffer2[offset + 7] = Number(value >> 56n & 0xffn);
  } else {
    buffer2[offset] = Number(value >> 56n & 0xffn);
    buffer2[offset + 1] = Number(value >> 48n & 0xffn);
    buffer2[offset + 2] = Number(value >> 40n & 0xffn);
    buffer2[offset + 3] = Number(value >> 32n & 0xffn);
    buffer2[offset + 4] = Number(value >> 24n & 0xffn);
    buffer2[offset + 5] = Number(value >> 16n & 0xffn);
    buffer2[offset + 6] = Number(value >> 8n & 0xffn);
    buffer2[offset + 7] = Number(value & 0xffn);
  }
}

// node_modules/@yume-chan/no-data-view/esm/int8.js
function getInt8(buffer2, offset) {
  return buffer2[offset] << 24 >> 24;
}

// node_modules/@yume-chan/no-data-view/esm/uint16.js
function getUint16(buffer2, offset, littleEndian) {
  return littleEndian ? buffer2[offset] | buffer2[offset + 1] << 8 : buffer2[offset + 1] | buffer2[offset] << 8;
}
function setUint16(buffer2, offset, value, littleEndian) {
  if (littleEndian) {
    buffer2[offset] = value;
    buffer2[offset + 1] = value >> 8;
  } else {
    buffer2[offset] = value >> 8;
    buffer2[offset + 1] = value;
  }
}

// node_modules/@yume-chan/no-data-view/esm/uint32.js
function getUint32LittleEndian(buffer2, offset) {
  return (buffer2[offset] | buffer2[offset + 1] << 8 | buffer2[offset + 2] << 16 | buffer2[offset + 3] << 24) >>> 0;
}
function getUint32(buffer2, offset, littleEndian) {
  return littleEndian ? (buffer2[offset] | buffer2[offset + 1] << 8 | buffer2[offset + 2] << 16 | buffer2[offset + 3] << 24) >>> 0 : (buffer2[offset] << 24 | buffer2[offset + 1] << 16 | buffer2[offset + 2] << 8 | buffer2[offset + 3]) >>> 0;
}
function setUint32LittleEndian(buffer2, offset, value) {
  buffer2[offset] = value;
  buffer2[offset + 1] = value >> 8;
  buffer2[offset + 2] = value >> 16;
  buffer2[offset + 3] = value >> 24;
}
function setUint32(buffer2, offset, value, littleEndian) {
  if (littleEndian) {
    buffer2[offset] = value;
    buffer2[offset + 1] = value >> 8;
    buffer2[offset + 2] = value >> 16;
    buffer2[offset + 3] = value >> 24;
  } else {
    buffer2[offset] = value >> 24;
    buffer2[offset + 1] = value >> 16;
    buffer2[offset + 2] = value >> 8;
    buffer2[offset + 3] = value;
  }
}

// node_modules/@yume-chan/no-data-view/esm/uint64.js
function getUint64BigEndian(buffer2, offset) {
  return BigInt(buffer2[offset]) << 56n | BigInt(buffer2[offset + 1]) << 48n | BigInt(buffer2[offset + 2]) << 40n | BigInt(buffer2[offset + 3]) << 32n | BigInt(buffer2[offset + 4]) << 24n | BigInt(buffer2[offset + 5]) << 16n | BigInt(buffer2[offset + 6]) << 8n | BigInt(buffer2[offset + 7]);
}
function getUint64(buffer2, offset, littleEndian) {
  return littleEndian ? BigInt(buffer2[offset]) | BigInt(buffer2[offset + 1]) << 8n | BigInt(buffer2[offset + 2]) << 16n | BigInt(buffer2[offset + 3]) << 24n | BigInt(buffer2[offset + 4]) << 32n | BigInt(buffer2[offset + 5]) << 40n | BigInt(buffer2[offset + 6]) << 48n | BigInt(buffer2[offset + 7]) << 56n : BigInt(buffer2[offset]) << 56n | BigInt(buffer2[offset + 1]) << 48n | BigInt(buffer2[offset + 2]) << 40n | BigInt(buffer2[offset + 3]) << 32n | BigInt(buffer2[offset + 4]) << 24n | BigInt(buffer2[offset + 5]) << 16n | BigInt(buffer2[offset + 6]) << 8n | BigInt(buffer2[offset + 7]);
}
function setUint64(buffer2, offset, value, littleEndian) {
  if (littleEndian) {
    buffer2[offset] = Number(value & 0xffn);
    buffer2[offset + 1] = Number(value >> 8n & 0xffn);
    buffer2[offset + 2] = Number(value >> 16n & 0xffn);
    buffer2[offset + 3] = Number(value >> 24n & 0xffn);
    buffer2[offset + 4] = Number(value >> 32n & 0xffn);
    buffer2[offset + 5] = Number(value >> 40n & 0xffn);
    buffer2[offset + 6] = Number(value >> 48n & 0xffn);
    buffer2[offset + 7] = Number(value >> 56n & 0xffn);
  } else {
    buffer2[offset] = Number(value >> 56n & 0xffn);
    buffer2[offset + 1] = Number(value >> 48n & 0xffn);
    buffer2[offset + 2] = Number(value >> 40n & 0xffn);
    buffer2[offset + 3] = Number(value >> 32n & 0xffn);
    buffer2[offset + 4] = Number(value >> 24n & 0xffn);
    buffer2[offset + 5] = Number(value >> 16n & 0xffn);
    buffer2[offset + 6] = Number(value >> 8n & 0xffn);
    buffer2[offset + 7] = Number(value & 0xffn);
  }
}

// node_modules/@yume-chan/struct/esm/number.js
// @__NO_SIDE_EFFECTS__
function factory(size, serialize, deserialize) {
  const result = () => result;
  result.size = size;
  result.serialize = serialize;
  result.deserialize = deserialize;
  return result;
}
var u8 = /* @__PURE__ */ factory(1, (value, { buffer: buffer2, index }) => {
  buffer2[index] = value;
}, bipedal(function* (then, { reader }) {
  const data = yield* then(reader.readExactly(1));
  return data[0];
}));
var s8 = /* @__PURE__ */ factory(1, (value, { buffer: buffer2, index }) => {
  buffer2[index] = value;
}, bipedal(function* (then, { reader }) {
  const data = yield* then(reader.readExactly(1));
  return getInt8(data, 0);
}));
var u16 = /* @__PURE__ */ factory(2, (value, { buffer: buffer2, index, littleEndian }) => {
  setUint16(buffer2, index, value, littleEndian);
}, bipedal(function* (then, { reader, littleEndian }) {
  const data = yield* then(reader.readExactly(2));
  return getUint16(data, 0, littleEndian);
}));
var s16 = /* @__PURE__ */ factory(2, (value, { buffer: buffer2, index, littleEndian }) => {
  setInt16(buffer2, index, value, littleEndian);
}, bipedal(function* (then, { reader, littleEndian }) {
  const data = yield* then(reader.readExactly(2));
  return getInt16(data, 0, littleEndian);
}));
var u32 = /* @__PURE__ */ factory(4, (value, { buffer: buffer2, index, littleEndian }) => {
  setUint32(buffer2, index, value, littleEndian);
}, bipedal(function* (then, { reader, littleEndian }) {
  const data = yield* then(reader.readExactly(4));
  return getUint32(data, 0, littleEndian);
}));
var s32 = /* @__PURE__ */ factory(4, (value, { buffer: buffer2, index, littleEndian }) => {
  setInt32(buffer2, index, value, littleEndian);
}, bipedal(function* (then, { reader, littleEndian }) {
  const data = yield* then(reader.readExactly(4));
  return getInt32(data, 0, littleEndian);
}));
var u64 = /* @__PURE__ */ factory(8, (value, { buffer: buffer2, index, littleEndian }) => {
  setUint64(buffer2, index, value, littleEndian);
}, bipedal(function* (then, { reader, littleEndian }) {
  const data = yield* then(reader.readExactly(8));
  return getUint64(data, 0, littleEndian);
}));
var s64 = /* @__PURE__ */ factory(8, (value, { buffer: buffer2, index, littleEndian }) => {
  setInt64(buffer2, index, value, littleEndian);
}, bipedal(function* (then, { reader, littleEndian }) {
  const data = yield* then(reader.readExactly(8));
  return getInt64(data, 0, littleEndian);
}));

// node_modules/@yume-chan/struct/esm/readable.js
var ExactReadableEndedError = class extends Error {
  constructor() {
    super("ExactReadable ended");
  }
};

// node_modules/@yume-chan/struct/esm/utils.js
var { TextEncoder: TextEncoder2, TextDecoder: TextDecoder2 } = globalThis;
var SharedEncoder = /* @__PURE__ */ new TextEncoder2();
var SharedDecoder = /* @__PURE__ */ new TextDecoder2();
// @__NO_SIDE_EFFECTS__
function encodeUtf8(input) {
  return SharedEncoder.encode(input);
}
// @__NO_SIDE_EFFECTS__
function decodeUtf8(buffer2) {
  return SharedDecoder.decode(buffer2);
}

// node_modules/@yume-chan/struct/esm/string.js
// @__NO_SIDE_EFFECTS__
function _string(lengthOrField) {
  const field = buffer(lengthOrField, {
    convert: decodeUtf8,
    back: encodeUtf8
  });
  field.as = () => field;
  return field;
}
var string = _string;

// node_modules/@yume-chan/struct/esm/struct.js
var StructDeserializeError = class extends Error {
  constructor(message) {
    super(message);
  }
};
var StructNotEnoughDataError = class extends StructDeserializeError {
  constructor() {
    super("The underlying readable was ended before the struct was fully deserialized");
  }
};
var StructEmptyError = class extends StructDeserializeError {
  constructor() {
    super("The underlying readable doesn't contain any more struct");
  }
};
// @__NO_SIDE_EFFECTS__
function struct(fields, options) {
  const fieldList = Object.entries(fields);
  const size = fieldList.reduce((sum, [, field]) => sum + field.size, 0);
  const littleEndian = !!options.littleEndian;
  const extra = options.extra ? Object.getOwnPropertyDescriptors(options.extra) : void 0;
  return {
    fields,
    size,
    extra: options.extra,
    serialize(runtimeStruct, buffer2) {
      for (const [key, field] of fieldList) {
        if (key in runtimeStruct) {
          field.preSerialize?.(runtimeStruct[key], runtimeStruct);
        }
      }
      const sizes = fieldList.map(([key, field]) => field.dynamicSize?.(runtimeStruct[key]) ?? field.size);
      const size2 = sizes.reduce((sum, size3) => sum + size3, 0);
      let externalBuffer = false;
      if (buffer2) {
        if (buffer2.length < size2) {
          throw new Error("Buffer too small");
        }
        externalBuffer = true;
      } else {
        buffer2 = new Uint8Array(size2);
      }
      const context = {
        buffer: buffer2,
        index: 0,
        littleEndian
      };
      for (const [index, [key, field]] of fieldList.entries()) {
        field.serialize(runtimeStruct[key], context);
        context.index += sizes[index];
      }
      if (externalBuffer) {
        return size2;
      } else {
        return buffer2;
      }
    },
    deserialize: bipedal(function* (then, reader) {
      const startPosition = reader.position;
      const runtimeStruct = {};
      const context = {
        reader,
        runtimeStruct,
        littleEndian
      };
      try {
        for (const [key, field] of fieldList) {
          runtimeStruct[key] = yield* then(field.deserialize(context));
        }
      } catch (e) {
        if (!(e instanceof ExactReadableEndedError)) {
          throw e;
        }
        if (reader.position === startPosition) {
          throw new StructEmptyError();
        } else {
          throw new StructNotEnoughDataError();
        }
      }
      if (extra) {
        Object.defineProperties(runtimeStruct, extra);
      }
      if (options.postDeserialize) {
        return options.postDeserialize.call(runtimeStruct, runtimeStruct);
      } else {
        return runtimeStruct;
      }
    })
  };
}

// node_modules/@yume-chan/stream-extra/esm/stream.js
var { AbortController } = globalThis;
var ReadableStream2 = /* @__PURE__ */ (() => {
  const { ReadableStream: ReadableStream4 } = globalThis;
  if (!ReadableStream4.from) {
    ReadableStream4.from = function(iterable) {
      const iterator = Symbol.asyncIterator in iterable ? iterable[Symbol.asyncIterator]() : iterable[Symbol.iterator]();
      return new ReadableStream4({
        async pull(controller) {
          const result = await iterator.next();
          if (result.done) {
            controller.close();
            return;
          }
          controller.enqueue(result.value);
        },
        async cancel(reason) {
          await iterator.return?.(reason);
        }
      });
    };
  }
  if (!ReadableStream4.prototype[Symbol.asyncIterator] || !ReadableStream4.prototype.values) {
    ReadableStream4.prototype.values = async function* (options) {
      const reader = this.getReader();
      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) {
            return;
          }
          yield value;
        }
      } finally {
        if (!options?.preventCancel) {
          await reader.cancel();
        }
        reader.releaseLock();
      }
    };
    ReadableStream4.prototype[Symbol.asyncIterator] = // eslint-disable-next-line @typescript-eslint/unbound-method
    ReadableStream4.prototype.values;
  }
  return ReadableStream4;
})();
var { WritableStream, TransformStream } = globalThis;

// node_modules/@yume-chan/stream-extra/esm/push-readable.js
var PushReadableStream = class extends ReadableStream2 {
  /**
   * Create a new `PushReadableStream` from a source.
   *
   * @param source If `source` returns a `Promise`, the stream will be closed
   * when the `Promise` is resolved, and be errored when the `Promise` is rejected.
   * @param strategy
   */
  constructor(source, strategy, logger) {
    let waterMarkLow;
    let zeroHighWaterMarkAllowEnqueue = false;
    const abortController = new AbortController();
    super({
      start: (controller) => {
        const result = source({
          abortSignal: abortController.signal,
          enqueue: async (chunk) => {
            logger?.({
              source: "producer",
              operation: "enqueue",
              value: chunk,
              phase: "start"
            });
            if (abortController.signal.aborted) {
              logger?.({
                source: "producer",
                operation: "enqueue",
                value: chunk,
                phase: "ignored"
              });
              return;
            }
            if (controller.desiredSize === null) {
              controller.enqueue(chunk);
              return;
            }
            if (zeroHighWaterMarkAllowEnqueue) {
              zeroHighWaterMarkAllowEnqueue = false;
              controller.enqueue(chunk);
              logger?.({
                source: "producer",
                operation: "enqueue",
                value: chunk,
                phase: "complete"
              });
              return;
            }
            if (controller.desiredSize <= 0) {
              logger?.({
                source: "producer",
                operation: "enqueue",
                value: chunk,
                phase: "waiting"
              });
              waterMarkLow = new PromiseResolver();
              await waterMarkLow.promise;
              if (abortController.signal.aborted) {
                logger?.({
                  source: "producer",
                  operation: "enqueue",
                  value: chunk,
                  phase: "ignored"
                });
                return;
              }
            }
            controller.enqueue(chunk);
            logger?.({
              source: "producer",
              operation: "enqueue",
              value: chunk,
              phase: "complete"
            });
          },
          close() {
            logger?.({
              source: "producer",
              operation: "close",
              explicit: true,
              phase: "start"
            });
            if (abortController.signal.aborted) {
              logger?.({
                source: "producer",
                operation: "close",
                explicit: true,
                phase: "ignored"
              });
              return;
            }
            controller.close();
            logger?.({
              source: "producer",
              operation: "close",
              explicit: true,
              phase: "complete"
            });
          },
          error(e) {
            logger?.({
              source: "producer",
              operation: "error",
              explicit: true,
              phase: "start"
            });
            controller.error(e);
            logger?.({
              source: "producer",
              operation: "error",
              explicit: true,
              phase: "complete"
            });
          }
        });
        if (result && "then" in result) {
          result.then(() => {
            logger?.({
              source: "producer",
              operation: "close",
              explicit: false,
              phase: "start"
            });
            try {
              controller.close();
              logger?.({
                source: "producer",
                operation: "close",
                explicit: false,
                phase: "complete"
              });
            } catch {
              logger?.({
                source: "producer",
                operation: "close",
                explicit: false,
                phase: "ignored"
              });
            }
          }, (e) => {
            logger?.({
              source: "producer",
              operation: "error",
              explicit: false,
              phase: "start"
            });
            controller.error(e);
            logger?.({
              source: "producer",
              operation: "error",
              explicit: false,
              phase: "complete"
            });
          });
        }
      },
      pull: () => {
        logger?.({
          source: "consumer",
          operation: "pull",
          phase: "start"
        });
        if (waterMarkLow) {
          waterMarkLow.resolve();
        } else if (strategy?.highWaterMark === 0) {
          zeroHighWaterMarkAllowEnqueue = true;
        }
        logger?.({
          source: "consumer",
          operation: "pull",
          phase: "complete"
        });
      },
      cancel: (reason) => {
        logger?.({
          source: "consumer",
          operation: "cancel",
          phase: "start"
        });
        abortController.abort(reason);
        waterMarkLow?.resolve();
        logger?.({
          source: "consumer",
          operation: "cancel",
          phase: "complete"
        });
      }
    }, strategy);
  }
};

// node_modules/@yume-chan/stream-extra/esm/try-close.js
function tryClose(controller) {
  try {
    controller.close();
    return true;
  } catch {
    return false;
  }
}
async function tryCancel(stream) {
  try {
    await stream.cancel();
    return true;
  } catch {
    return false;
  }
}

// node_modules/@yume-chan/stream-extra/esm/buffered.js
var BufferedReadableStream = class {
  #buffered;
  // PERF: `subarray` is slow
  // don't use it until absolutely necessary
  #bufferedOffset = 0;
  #bufferedLength = 0;
  #position = 0;
  get position() {
    return this.#position;
  }
  stream;
  reader;
  constructor(stream) {
    this.stream = stream;
    this.reader = stream.getReader();
  }
  #readBuffered(length) {
    if (!this.#buffered) {
      return void 0;
    }
    const value = this.#buffered.subarray(this.#bufferedOffset, this.#bufferedOffset + length);
    if (this.#bufferedLength > length) {
      this.#position += length;
      this.#bufferedOffset += length;
      this.#bufferedLength -= length;
      return value;
    }
    this.#position += this.#bufferedLength;
    this.#buffered = void 0;
    this.#bufferedOffset = 0;
    this.#bufferedLength = 0;
    return value;
  }
  async #readSource(length) {
    const { done, value } = await this.reader.read();
    if (done) {
      throw new ExactReadableEndedError();
    }
    if (value.length > length) {
      this.#buffered = value;
      this.#bufferedOffset = length;
      this.#bufferedLength = value.length - length;
      this.#position += length;
      return value.subarray(0, length);
    }
    this.#position += value.length;
    return value;
  }
  iterateExactly(length) {
    let state = this.#buffered ? 0 : 1;
    return {
      next: () => {
        switch (state) {
          case 0: {
            const value = this.#readBuffered(length);
            if (value.length === length) {
              state = 2;
            } else {
              length -= value.length;
              state = 1;
            }
            return { done: false, value };
          }
          case 1:
            state = 3;
            return {
              done: false,
              value: this.#readSource(length).then((value) => {
                if (value.length === length) {
                  state = 2;
                } else {
                  length -= value.length;
                  state = 1;
                }
                return value;
              })
            };
          case 2:
            return { done: true, value: void 0 };
          case 3:
            throw new Error("Can't call `next` before previous Promise resolves");
          default:
            throw new Error("unreachable");
        }
      }
    };
  }
  readExactly = bipedal(function* (then, length) {
    let result;
    let index = 0;
    const initial = this.#readBuffered(length);
    if (initial) {
      if (initial.length === length) {
        return initial;
      }
      result = new Uint8Array(length);
      result.set(initial, index);
      index += initial.length;
      length -= initial.length;
    } else {
      result = new Uint8Array(length);
    }
    while (length > 0) {
      const value = yield* then(this.#readSource(length));
      result.set(value, index);
      index += value.length;
      length -= value.length;
    }
    return result;
  });
  /**
   * Return a readable stream with unconsumed data (if any) and
   * all data from the wrapped stream.
   * @returns A `ReadableStream`
   */
  release() {
    if (this.#bufferedLength > 0) {
      return new PushReadableStream(async (controller) => {
        const buffered = this.#buffered.subarray(this.#bufferedOffset);
        await controller.enqueue(buffered);
        controller.abortSignal.addEventListener("abort", () => {
          void tryCancel(this.reader);
        });
        while (true) {
          const { done, value } = await this.reader.read();
          if (done) {
            return;
          }
          await controller.enqueue(value);
        }
      });
    } else {
      this.reader.releaseLock();
      return this.stream;
    }
  }
  async cancel(reason) {
    await this.reader.cancel(reason);
  }
};

// node_modules/@yume-chan/stream-extra/esm/buffered-transform.js
var BufferedTransformStream = class {
  #readable;
  get readable() {
    return this.#readable;
  }
  #writable;
  get writable() {
    return this.#writable;
  }
  constructor(transform) {
    let sourceStreamController;
    const buffered = new BufferedReadableStream(new PushReadableStream((controller) => {
      sourceStreamController = controller;
    }));
    this.#readable = new ReadableStream2({
      async pull(controller) {
        try {
          const value = await transform(buffered);
          controller.enqueue(value);
        } catch (e) {
          if (e instanceof StructEmptyError) {
            controller.close();
            return;
          }
          throw e;
        }
      },
      cancel: (reason) => {
        return buffered.cancel(reason);
      }
    });
    this.#writable = new WritableStream({
      async write(chunk) {
        await sourceStreamController.enqueue(chunk);
      },
      abort() {
        sourceStreamController.close();
      },
      close() {
        sourceStreamController.close();
      }
    });
  }
};

// node_modules/@yume-chan/stream-extra/esm/concat.js
var ConcatStringStream = class {
  // PERF: rope (concat strings) is faster than `[].join('')`
  #result = "";
  #resolver = new PromiseResolver();
  #writable = new WritableStream({
    write: (chunk) => {
      this.#result += chunk;
    },
    close: () => {
      this.#resolver.resolve(this.#result);
      this.#readableController.enqueue(this.#result);
      this.#readableController.close();
    },
    abort: (reason) => {
      this.#resolver.reject(reason);
      this.#readableController.error(reason);
    }
  });
  get writable() {
    return this.#writable;
  }
  #readableController;
  #readable = new ReadableStream2({
    start: (controller) => {
      this.#readableController = controller;
    }
  });
  get readable() {
    return this.#readable;
  }
  constructor() {
    void Object.defineProperties(this.#readable, {
      then: {
        get: () => this.#resolver.promise.then.bind(this.#resolver.promise)
      },
      catch: {
        get: () => this.#resolver.promise.catch.bind(this.#resolver.promise)
      },
      finally: {
        get: () => this.#resolver.promise.finally.bind(this.#resolver.promise)
      }
    });
  }
};

// node_modules/@yume-chan/stream-extra/esm/task.js
var { console: console2 } = globalThis;
var createTask = /* @__PURE__ */ (() => console2?.createTask?.bind(console2) ?? (() => ({
  run(callback) {
    return callback();
  }
})))();

// node_modules/@yume-chan/stream-extra/esm/consumable.js
var WritableStream2 = class extends WritableStream {
  static async write(writer, value) {
    const consumable = new Consumable(value);
    await writer.write(consumable);
    await consumable.consumed;
  }
  constructor(sink, strategy) {
    let wrappedStrategy;
    if (strategy) {
      wrappedStrategy = {};
      if ("highWaterMark" in strategy) {
        wrappedStrategy.highWaterMark = strategy.highWaterMark;
      }
      if ("size" in strategy) {
        wrappedStrategy.size = (chunk) => {
          return strategy.size(chunk instanceof Consumable ? chunk.value : chunk);
        };
      }
    }
    super({
      start(controller) {
        return sink.start?.(controller);
      },
      async write(chunk, controller) {
        await chunk.tryConsume((chunk2) => sink.write?.(chunk2, controller));
      },
      abort(reason) {
        return sink.abort?.(reason);
      },
      close() {
        return sink.close?.();
      }
    }, wrappedStrategy);
  }
};
var ReadableStream3 = class _ReadableStream extends ReadableStream2 {
  static async enqueue(controller, chunk) {
    const output = new Consumable(chunk);
    controller.enqueue(output);
    await output.consumed;
  }
  constructor(source, strategy) {
    let wrappedController;
    let wrappedStrategy;
    if (strategy) {
      wrappedStrategy = {};
      if ("highWaterMark" in strategy) {
        wrappedStrategy.highWaterMark = strategy.highWaterMark;
      }
      if ("size" in strategy) {
        wrappedStrategy.size = (chunk) => {
          return strategy.size(chunk.value);
        };
      }
    }
    super({
      async start(controller) {
        wrappedController = {
          async enqueue(chunk) {
            await _ReadableStream.enqueue(controller, chunk);
          },
          close() {
            controller.close();
          },
          error(reason) {
            controller.error(reason);
          }
        };
        await source.start?.(wrappedController);
      },
      async pull() {
        await source.pull?.(wrappedController);
      },
      async cancel(reason) {
        await source.cancel?.(reason);
      }
    }, wrappedStrategy);
  }
};
var Consumable = class {
  static WritableStream = WritableStream2;
  static ReadableStream = ReadableStream3;
  #task;
  #resolver;
  value;
  consumed;
  constructor(value) {
    this.#task = createTask("Consumable");
    this.value = value;
    this.#resolver = new PromiseResolver();
    this.consumed = this.#resolver.promise;
  }
  consume() {
    this.#resolver.resolve();
  }
  error(error) {
    this.#resolver.reject(error);
  }
  tryConsume(callback) {
    try {
      let result = this.#task.run(() => callback(this.value));
      if (isPromiseLike(result)) {
        result = result.then((value) => {
          this.#resolver.resolve();
          return value;
        }, (e) => {
          this.#resolver.reject(e);
          throw e;
        });
      } else {
        this.#resolver.resolve();
      }
      return result;
    } catch (e) {
      this.#resolver.reject(e);
      throw e;
    }
  }
};

// node_modules/@yume-chan/stream-extra/esm/maybe-consumable-ns.js
var maybe_consumable_ns_exports = {};
__export(maybe_consumable_ns_exports, {
  WritableStream: () => WritableStream3,
  getValue: () => getValue,
  tryConsume: () => tryConsume
});
function getValue(value) {
  return value instanceof Consumable ? value.value : value;
}
function tryConsume(value, callback) {
  if (value instanceof Consumable) {
    return value.tryConsume(callback);
  } else {
    return callback(value);
  }
}
var WritableStream3 = class extends WritableStream {
  constructor(sink, strategy) {
    let wrappedStrategy;
    if (strategy) {
      wrappedStrategy = {};
      if ("highWaterMark" in strategy) {
        wrappedStrategy.highWaterMark = strategy.highWaterMark;
      }
      if ("size" in strategy) {
        wrappedStrategy.size = (chunk) => {
          return strategy.size(chunk instanceof Consumable ? chunk.value : chunk);
        };
      }
    }
    super({
      start(controller) {
        return sink.start?.(controller);
      },
      async write(chunk, controller) {
        await tryConsume(chunk, (chunk2) => sink.write?.(chunk2, controller));
      },
      abort(reason) {
        return sink.abort?.(reason);
      },
      close() {
        return sink.close?.();
      }
    }, wrappedStrategy);
  }
};

// node_modules/@yume-chan/stream-extra/esm/distribution.js
var BufferCombiner = class {
  #capacity;
  #buffer;
  #offset;
  #available;
  constructor(size) {
    this.#capacity = size;
    this.#buffer = new Uint8Array(size);
    this.#offset = 0;
    this.#available = size;
  }
  /**
   * Pushes data to the combiner.
   * @param data The input data to be split or combined.
   * @returns
   * A generator that yields buffers of specified size.
   * It may yield the same buffer multiple times, consume the data before calling `next`.
   */
  *push(data) {
    let offset = 0;
    let available = data.length;
    if (this.#offset !== 0) {
      if (available >= this.#available) {
        this.#buffer.set(data.subarray(0, this.#available), this.#offset);
        offset += this.#available;
        available -= this.#available;
        yield this.#buffer;
        this.#offset = 0;
        this.#available = this.#capacity;
        if (available === 0) {
          return;
        }
      } else {
        this.#buffer.set(data, this.#offset);
        this.#offset += available;
        this.#available -= available;
        return;
      }
    }
    while (available >= this.#capacity) {
      const end = offset + this.#capacity;
      yield data.subarray(offset, end);
      offset = end;
      available -= this.#capacity;
    }
    if (available > 0) {
      this.#buffer.set(data.subarray(offset), this.#offset);
      this.#offset += available;
      this.#available -= available;
    }
  }
  flush() {
    if (this.#offset === 0) {
      return void 0;
    }
    const output = this.#buffer.subarray(0, this.#offset);
    this.#offset = 0;
    this.#available = this.#capacity;
    return output;
  }
};
var DistributionStream = class extends TransformStream {
  constructor(size, combine = false) {
    const combiner = combine ? new BufferCombiner(size) : void 0;
    super({
      async transform(chunk, controller) {
        await maybe_consumable_ns_exports.tryConsume(chunk, async (chunk2) => {
          if (combiner) {
            for (const buffer2 of combiner.push(chunk2)) {
              await Consumable.ReadableStream.enqueue(controller, buffer2);
            }
          } else {
            let offset = 0;
            let available = chunk2.length;
            while (available > 0) {
              const end = offset + size;
              await Consumable.ReadableStream.enqueue(controller, chunk2.subarray(offset, end));
              offset = end;
              available -= size;
            }
          }
        });
      },
      flush(controller) {
        if (combiner) {
          const data = combiner.flush();
          if (data) {
            controller.enqueue(data);
          }
        }
      }
    });
  }
};

// node_modules/@yume-chan/stream-extra/esm/wrap-readable.js
function getWrappedReadableStream(wrapper, controller) {
  if ("start" in wrapper) {
    return wrapper.start(controller);
  } else if (typeof wrapper === "function") {
    return wrapper(controller);
  } else {
    return wrapper;
  }
}
var WrapReadableStream = class extends ReadableStream2 {
  readable;
  #reader;
  constructor(wrapper, strategy) {
    super({
      start: async (controller) => {
        const readable = await getWrappedReadableStream(wrapper, controller);
        this.readable = readable;
        this.#reader = this.readable.getReader();
      },
      pull: async (controller) => {
        const { done, value } = await this.#reader.read().catch((e) => {
          if ("error" in wrapper) {
            wrapper.error(e);
          }
          throw e;
        });
        if (done) {
          controller.close();
          if ("close" in wrapper) {
            await wrapper.close?.();
          }
        } else {
          controller.enqueue(value);
        }
      },
      cancel: async (reason) => {
        await this.#reader.cancel(reason);
        if ("cancel" in wrapper) {
          await wrapper.cancel?.(reason);
        }
      }
    }, strategy);
  }
};

// node_modules/@yume-chan/stream-extra/esm/duplex.js
var NOOP = () => {
};
var DuplexStreamFactory = class {
  #readableControllers = [];
  #writers = [];
  #writableClosed = false;
  get writableClosed() {
    return this.#writableClosed;
  }
  #closed = new PromiseResolver();
  get closed() {
    return this.#closed.promise;
  }
  #options;
  constructor(options) {
    this.#options = options ?? {};
  }
  wrapReadable(readable, strategy) {
    return new WrapReadableStream({
      start: (controller) => {
        this.#readableControllers.push(controller);
        return readable;
      },
      cancel: async () => {
        await this.close();
      },
      close: async () => {
        await this.dispose();
      }
    }, strategy);
  }
  createWritable(stream) {
    const writer = stream.getWriter();
    this.#writers.push(writer);
    return new WritableStream({
      write: async (chunk) => {
        await writer.write(chunk);
      },
      abort: async (reason) => {
        await writer.abort(reason);
        await this.close();
      },
      close: async () => {
        await writer.close().catch(NOOP);
        await this.close();
      }
    });
  }
  async close() {
    if (this.#writableClosed) {
      return;
    }
    this.#writableClosed = true;
    if (await this.#options.close?.() !== false) {
      await this.dispose();
    }
    for (const writer of this.#writers) {
      writer.close().catch(NOOP);
    }
  }
  async dispose() {
    this.#writableClosed = true;
    this.#closed.resolve();
    for (const controller of this.#readableControllers) {
      tryClose(controller);
    }
    await this.#options.dispose?.();
  }
};

// node_modules/@yume-chan/stream-extra/esm/encoding.js
var Global = globalThis;
var TextDecoderStream = Global.TextDecoderStream;
var TextEncoderStream = Global.TextEncoderStream;

// node_modules/@yume-chan/stream-extra/esm/pipe-from.js
function pipeFrom(writable, pair) {
  const writer = pair.writable.getWriter();
  const pipe = pair.readable.pipeTo(writable);
  return new WritableStream({
    async write(chunk) {
      await writer.write(chunk);
    },
    async close() {
      await writer.close();
      await pipe;
    }
  });
}

// node_modules/@yume-chan/stream-extra/esm/struct-deserialize.js
var StructDeserializeStream = class extends BufferedTransformStream {
  constructor(struct2) {
    super((stream) => {
      return struct2.deserialize(stream);
    });
  }
};

// node_modules/@yume-chan/event/esm/disposable.js
var AutoDisposable = class {
  #disposables = [];
  constructor() {
    this.dispose = this.dispose.bind(this);
  }
  addDisposable(disposable) {
    this.#disposables.push(disposable);
    return disposable;
  }
  dispose() {
    for (const disposable of this.#disposables) {
      disposable.dispose();
    }
    this.#disposables = [];
  }
};

// node_modules/@yume-chan/event/esm/event-emitter.js
var EventEmitter = class {
  listeners = [];
  constructor() {
    this.event = this.event.bind(this);
  }
  addEventListener(info) {
    this.listeners.push(info);
    const remove = () => {
      const index = this.listeners.indexOf(info);
      if (index !== -1) {
        this.listeners.splice(index, 1);
      }
    };
    remove.dispose = remove;
    return remove;
  }
  event = (listener, thisArg, ...args) => {
    const info = {
      listener,
      thisArg,
      args
    };
    return this.addEventListener(info);
  };
  fire(e) {
    for (const info of this.listeners.slice()) {
      info.listener.apply(info.thisArg, [e, ...info.args]);
    }
  }
  dispose() {
    this.listeners.length = 0;
  }
};

// node_modules/@yume-chan/adb/esm/commands/base.js
var AdbCommandBase = class extends AutoDisposable {
  adb;
  constructor(adb2) {
    super();
    this.adb = adb2;
  }
};

// node_modules/@yume-chan/adb/esm/commands/framebuffer.js
var Version = struct({ version: u32 }, { littleEndian: true });
var AdbFrameBufferV1 = struct({
  bpp: u32,
  size: u32,
  width: u32,
  height: u32,
  red_offset: u32,
  red_length: u32,
  blue_offset: u32,
  blue_length: u32,
  green_offset: u32,
  green_length: u32,
  alpha_offset: u32,
  alpha_length: u32,
  data: buffer("size")
}, { littleEndian: true });
var AdbFrameBufferV2 = struct({
  bpp: u32,
  colorSpace: u32,
  size: u32,
  width: u32,
  height: u32,
  red_offset: u32,
  red_length: u32,
  blue_offset: u32,
  blue_length: u32,
  green_offset: u32,
  green_length: u32,
  alpha_offset: u32,
  alpha_length: u32,
  data: buffer("size")
}, { littleEndian: true });
var AdbFrameBufferError = class extends Error {
  constructor(message, options) {
    super(message, options);
  }
};
var AdbFrameBufferUnsupportedVersionError = class extends AdbFrameBufferError {
  constructor(version) {
    super(`Unsupported FrameBuffer version ${version}`);
  }
};
var AdbFrameBufferForbiddenError = class extends AdbFrameBufferError {
  constructor() {
    super("FrameBuffer is disabled by current app");
  }
};
async function framebuffer(adb2) {
  const socket = await adb2.createSocket("framebuffer:");
  const stream = new BufferedReadableStream(socket.readable);
  let version;
  try {
    ({ version } = await Version.deserialize(stream));
  } catch (e) {
    if (e instanceof StructEmptyError) {
      throw new AdbFrameBufferForbiddenError();
    }
    throw e;
  }
  switch (version) {
    case 1:
      return await AdbFrameBufferV1.deserialize(stream);
    case 2:
      return await AdbFrameBufferV2.deserialize(stream);
    default:
      throw new AdbFrameBufferUnsupportedVersionError(version);
  }
}

// node_modules/@yume-chan/adb/esm/commands/power.js
var AdbPower = class extends AdbCommandBase {
  reboot(mode = "") {
    return this.adb.createSocketAndWait(`reboot:${mode}`);
  }
  bootloader() {
    return this.reboot("bootloader");
  }
  fastboot() {
    return this.reboot("fastboot");
  }
  recovery() {
    return this.reboot("recovery");
  }
  sideload() {
    return this.reboot("sideload");
  }
  /**
   * Reboot to Qualcomm Emergency Download (EDL) Mode.
   *
   * Only works on some Qualcomm devices.
   */
  qualcommEdlMode() {
    return this.reboot("edl");
  }
  powerOff() {
    return this.adb.subprocess.spawnAndWaitLegacy(["reboot", "-p"]);
  }
  powerButton(longPress = false) {
    const args = ["input", "keyevent"];
    if (longPress) {
      args.push("--longpress");
    }
    args.push("POWER");
    return this.adb.subprocess.spawnAndWaitLegacy(args);
  }
  /**
   * Reboot to Samsung Odin download mode.
   *
   * Only works on Samsung devices.
   */
  samsungOdin() {
    return this.reboot("download");
  }
};

// node_modules/@yume-chan/adb/esm/utils/auto-reset-event.js
var AutoResetEvent = class {
  #set;
  #queue = [];
  constructor(initialSet = false) {
    this.#set = initialSet;
  }
  wait() {
    if (!this.#set) {
      this.#set = true;
      if (this.#queue.length === 0) {
        return Promise.resolve();
      }
    }
    const resolver = new PromiseResolver();
    this.#queue.push(resolver);
    return resolver.promise;
  }
  notifyOne() {
    if (this.#queue.length !== 0) {
      this.#queue.pop().resolve();
    } else {
      this.#set = false;
    }
  }
  dispose() {
    for (const item of this.#queue) {
      item.reject(new Error("The AutoResetEvent has been disposed"));
    }
    this.#queue.length = 0;
  }
};

// node_modules/@yume-chan/adb/esm/utils/base64.js
var [charToIndex, indexToChar, paddingChar] = /* @__PURE__ */ (() => {
  const charToIndex2 = [];
  const indexToChar2 = [];
  const paddingChar2 = "=".charCodeAt(0);
  function addRange(start, end) {
    const charCodeStart = start.charCodeAt(0);
    const charCodeEnd = end.charCodeAt(0);
    for (let charCode = charCodeStart; charCode <= charCodeEnd; charCode += 1) {
      charToIndex2[charCode] = indexToChar2.length;
      indexToChar2.push(charCode);
    }
  }
  addRange("A", "Z");
  addRange("a", "z");
  addRange("0", "9");
  addRange("+", "+");
  addRange("/", "/");
  return [charToIndex2, indexToChar2, paddingChar2];
})();
function calculateBase64EncodedLength(inputLength) {
  const remainder = inputLength % 3;
  const paddingLength = remainder !== 0 ? 3 - remainder : 0;
  return [(inputLength + paddingLength) / 3 * 4, paddingLength];
}
function encodeBase64(input, output) {
  const [outputLength, paddingLength] = calculateBase64EncodedLength(input.length);
  if (!output) {
    output = new Uint8Array(outputLength);
    encodeForward(input, output, paddingLength);
    return output;
  } else {
    if (output.length < outputLength) {
      throw new TypeError("output buffer is too small");
    }
    output = output.subarray(0, outputLength);
    if (input.buffer !== output.buffer) {
      encodeForward(input, output, paddingLength);
    } else if (output.byteOffset + output.length - (paddingLength + 1) <= input.byteOffset + input.length) {
      encodeForward(input, output, paddingLength);
    } else if (output.byteOffset >= input.byteOffset - 1) {
      encodeBackward(input, output, paddingLength);
    } else {
      throw new TypeError("input and output cannot overlap");
    }
    return outputLength;
  }
}
function encodeForward(input, output, paddingLength) {
  let inputIndex = 0;
  let outputIndex = 0;
  while (inputIndex < input.length - 2) {
    const x = input[inputIndex];
    inputIndex += 1;
    const y = input[inputIndex];
    inputIndex += 1;
    const z = input[inputIndex];
    inputIndex += 1;
    output[outputIndex] = indexToChar[x >> 2];
    outputIndex += 1;
    output[outputIndex] = indexToChar[(x & 3) << 4 | y >> 4];
    outputIndex += 1;
    output[outputIndex] = indexToChar[(y & 15) << 2 | z >> 6];
    outputIndex += 1;
    output[outputIndex] = indexToChar[z & 63];
    outputIndex += 1;
  }
  if (paddingLength === 2) {
    const x = input[inputIndex];
    inputIndex += 1;
    output[outputIndex] = indexToChar[x >> 2];
    outputIndex += 1;
    output[outputIndex] = indexToChar[(x & 3) << 4];
    outputIndex += 1;
    output[outputIndex] = paddingChar;
    outputIndex += 1;
    output[outputIndex] = paddingChar;
  } else if (paddingLength === 1) {
    const x = input[inputIndex];
    inputIndex += 1;
    const y = input[inputIndex];
    inputIndex += 1;
    output[outputIndex] = indexToChar[x >> 2];
    outputIndex += 1;
    output[outputIndex] = indexToChar[(x & 3) << 4 | y >> 4];
    outputIndex += 1;
    output[outputIndex] = indexToChar[(y & 15) << 2];
    outputIndex += 1;
    output[outputIndex] = paddingChar;
  }
}
function encodeBackward(input, output, paddingLength) {
  let inputIndex = input.length - 1;
  let outputIndex = output.length - 1;
  if (paddingLength === 2) {
    const x = input[inputIndex];
    inputIndex -= 1;
    output[outputIndex] = paddingChar;
    outputIndex -= 1;
    output[outputIndex] = paddingChar;
    outputIndex -= 1;
    output[outputIndex] = indexToChar[(x & 3) << 4];
    outputIndex -= 1;
    output[outputIndex] = indexToChar[x >> 2];
    outputIndex -= 1;
  } else if (paddingLength === 1) {
    const y = input[inputIndex];
    inputIndex -= 1;
    const x = input[inputIndex];
    inputIndex -= 1;
    output[outputIndex] = paddingChar;
    outputIndex -= 1;
    output[outputIndex] = indexToChar[(y & 15) << 2];
    outputIndex -= 1;
    output[outputIndex] = indexToChar[(x & 3) << 4 | y >> 4];
    outputIndex -= 1;
    output[outputIndex] = indexToChar[x >> 2];
    outputIndex -= 1;
  }
  while (inputIndex >= 0) {
    const z = input[inputIndex];
    inputIndex -= 1;
    const y = input[inputIndex];
    inputIndex -= 1;
    const x = input[inputIndex];
    inputIndex -= 1;
    output[outputIndex] = indexToChar[z & 63];
    outputIndex -= 1;
    output[outputIndex] = indexToChar[(y & 15) << 2 | z >> 6];
    outputIndex -= 1;
    output[outputIndex] = indexToChar[(x & 3) << 4 | y >> 4];
    outputIndex -= 1;
    output[outputIndex] = indexToChar[x >> 2];
    outputIndex -= 1;
  }
}

// node_modules/@yume-chan/adb/esm/utils/hex.js
function hexCharToNumber(char) {
  if (char < 48) {
    throw new TypeError(`Invalid hex char ${char}`);
  }
  if (char < 58) {
    return char - 48;
  }
  if (char < 65) {
    throw new TypeError(`Invalid hex char ${char}`);
  }
  if (char < 71) {
    return char - 55;
  }
  if (char < 97) {
    throw new TypeError(`Invalid hex char ${char}`);
  }
  if (char < 103) {
    return char - 87;
  }
  throw new TypeError(`Invalid hex char ${char}`);
}
function hexToNumber(data) {
  let result = 0;
  for (let i = 0; i < data.length; i += 1) {
    result = result << 4 | hexCharToNumber(data[i]);
  }
  return result;
}

// node_modules/@yume-chan/adb/esm/utils/no-op.js
var NOOP2 = /* @__NO_SIDE_EFFECTS__ */ () => {
};
function unreachable(...args) {
  throw new Error("Unreachable. Arguments:\n" + args.join("\n"));
}

// node_modules/@yume-chan/adb/esm/utils/sequence-equal.js
function sequenceEqual(a, b) {
  if (a.length !== b.length) {
    return false;
  }
  for (let i = 0; i < a.length; i += 1) {
    if (a[i] !== b[i]) {
      return false;
    }
  }
  return true;
}

// node_modules/@yume-chan/adb/esm/commands/reverse.js
var AdbReverseStringResponse = struct({
  length: string(4),
  content: string({
    field: "length",
    convert(value) {
      return Number.parseInt(value, 16);
    },
    back(value) {
      return value.toString(16).padStart(4, "0");
    }
  })
}, { littleEndian: true });
var AdbReverseError = class extends Error {
  constructor(message) {
    super(message);
  }
};
var AdbReverseNotSupportedError = class extends AdbReverseError {
  constructor() {
    super("ADB reverse tunnel is not supported on this device when connected wirelessly.");
  }
};
var AdbReverseErrorResponse = struct(
  /* @__PURE__ */ (() => AdbReverseStringResponse.fields)(),
  {
    littleEndian: true,
    postDeserialize: (value) => {
      if (value.content === "more than one device/emulator") {
        throw new AdbReverseNotSupportedError();
      } else {
        throw new AdbReverseError(value.content);
      }
    }
  }
);
function decimalToNumber(buffer2) {
  let value = 0;
  for (const byte of buffer2) {
    if (byte < 48 || byte > 57) {
      return value;
    }
    value = value * 10 + byte - 48;
  }
  return value;
}
var OKAY = encodeUtf8("OKAY");
var AdbReverseCommand = class {
  adb;
  #deviceAddressToLocalAddress = /* @__PURE__ */ new Map();
  constructor(adb2) {
    this.adb = adb2;
  }
  async createBufferedStream(service) {
    const socket = await this.adb.createSocket(service);
    return new BufferedReadableStream(socket.readable);
  }
  async sendRequest(service) {
    const stream = await this.createBufferedStream(service);
    const response = await stream.readExactly(4);
    if (!sequenceEqual(response, OKAY)) {
      await AdbReverseErrorResponse.deserialize(stream);
    }
    return stream;
  }
  /**
   * Get a list of all reverse port forwarding on the device.
   */
  async list() {
    const stream = await this.createBufferedStream("reverse:list-forward");
    const response = await AdbReverseStringResponse.deserialize(stream);
    return response.content.split("\n").filter((line) => !!line).map((line) => {
      const [deviceSerial, localName, remoteName] = line.split(" ");
      return { deviceSerial, localName, remoteName };
    });
  }
  /**
   * Add a reverse port forwarding for a program that already listens on a port.
   */
  async addExternal(deviceAddress, localAddress) {
    const stream = await this.sendRequest(`reverse:forward:${deviceAddress};${localAddress}`);
    if (deviceAddress.startsWith("tcp:")) {
      const position = stream.position;
      try {
        const length = hexToNumber(await stream.readExactly(4));
        const port = decimalToNumber(await stream.readExactly(length));
        deviceAddress = `tcp:${port}`;
      } catch (e) {
        if (e instanceof ExactReadableEndedError && stream.position === position) {
        } else {
          throw e;
        }
      }
    }
    return deviceAddress;
  }
  /**
   * Add a reverse port forwarding.
   */
  async add(deviceAddress, handler, localAddress) {
    localAddress = await this.adb.transport.addReverseTunnel(handler, localAddress);
    try {
      deviceAddress = await this.addExternal(deviceAddress, localAddress);
      this.#deviceAddressToLocalAddress.set(deviceAddress, localAddress);
      return deviceAddress;
    } catch (e) {
      await this.adb.transport.removeReverseTunnel(localAddress);
      throw e;
    }
  }
  /**
   * Remove a reverse port forwarding.
   */
  async remove(deviceAddress) {
    const localAddress = this.#deviceAddressToLocalAddress.get(deviceAddress);
    if (localAddress) {
      await this.adb.transport.removeReverseTunnel(localAddress);
    }
    await this.sendRequest(`reverse:killforward:${deviceAddress}`);
  }
  /**
   * Remove all reverse port forwarding, including the ones added by other programs.
   */
  async removeAll() {
    await this.adb.transport.clearReverseTunnels();
    this.#deviceAddressToLocalAddress.clear();
    await this.sendRequest(`reverse:killforward-all`);
  }
};

// node_modules/@yume-chan/adb/esm/commands/subprocess/protocols/none.js
var AdbSubprocessNoneProtocol = class _AdbSubprocessNoneProtocol {
  static isSupported() {
    return true;
  }
  static async pty(adb2, command) {
    return new _AdbSubprocessNoneProtocol(await adb2.createSocket(`shell:${command}`));
  }
  static async raw(adb2, command) {
    return new _AdbSubprocessNoneProtocol(await adb2.createSocket(`exec:${command}`));
  }
  #socket;
  // Legacy shell forwards all data to stdin.
  get stdin() {
    return this.#socket.writable;
  }
  /**
   * Legacy shell mixes stdout and stderr.
   */
  get stdout() {
    return this.#socket.readable;
  }
  #stderr;
  /**
   * `stderr` will always be empty.
   */
  get stderr() {
    return this.#stderr;
  }
  #exit;
  get exit() {
    return this.#exit;
  }
  constructor(socket) {
    this.#socket = socket;
    this.#stderr = new ReadableStream2({
      start: async (controller) => {
        await this.#socket.closed;
        controller.close();
      }
    });
    this.#exit = socket.closed.then(() => 0);
  }
  resize() {
  }
  async kill() {
    await this.#socket.close();
  }
};

// node_modules/@yume-chan/adb/esm/features.js
var AdbFeature = {
  ShellV2: "shell_v2",
  Cmd: "cmd",
  StatV2: "stat_v2",
  ListV2: "ls_v2",
  FixedPushMkdir: "fixed_push_mkdir",
  Abb: "abb",
  AbbExec: "abb_exec",
  SendReceiveV2: "sendrecv_v2",
  DelayedAck: "delayed_ack"
};

// node_modules/@yume-chan/adb/esm/commands/subprocess/protocols/shell.js
var AdbShellProtocolId = {
  Stdin: 0,
  Stdout: 1,
  Stderr: 2,
  Exit: 3,
  CloseStdin: 4,
  WindowSizeChange: 5
};
var AdbShellProtocolPacket = struct({
  id: u8(),
  data: buffer(u32)
}, { littleEndian: true });
var AdbSubprocessShellProtocol = class _AdbSubprocessShellProtocol {
  static isSupported(adb2) {
    return adb2.canUseFeature(AdbFeature.ShellV2);
  }
  static async pty(adb2, command) {
    return new _AdbSubprocessShellProtocol(await adb2.createSocket(`shell,v2,pty:${command}`));
  }
  static async raw(adb2, command) {
    return new _AdbSubprocessShellProtocol(await adb2.createSocket(`shell,v2,raw:${command}`));
  }
  #socket;
  #writer;
  #stdin;
  get stdin() {
    return this.#stdin;
  }
  #stdout;
  get stdout() {
    return this.#stdout;
  }
  #stderr;
  get stderr() {
    return this.#stderr;
  }
  #exit = new PromiseResolver();
  get exit() {
    return this.#exit.promise;
  }
  constructor(socket) {
    this.#socket = socket;
    let stdoutController;
    let stderrController;
    this.#stdout = new PushReadableStream((controller) => {
      stdoutController = controller;
    });
    this.#stderr = new PushReadableStream((controller) => {
      stderrController = controller;
    });
    socket.readable.pipeThrough(new StructDeserializeStream(AdbShellProtocolPacket)).pipeTo(new WritableStream({
      write: async (chunk) => {
        switch (chunk.id) {
          case AdbShellProtocolId.Exit:
            this.#exit.resolve(chunk.data[0]);
            break;
          case AdbShellProtocolId.Stdout:
            await stdoutController.enqueue(chunk.data);
            break;
          case AdbShellProtocolId.Stderr:
            await stderrController.enqueue(chunk.data);
            break;
        }
      }
    })).then(() => {
      stdoutController.close();
      stderrController.close();
      this.#exit.reject(new Error("Socket ended without exit message"));
    }, (e) => {
      stdoutController.error(e);
      stderrController.error(e);
      this.#exit.reject(e);
    });
    this.#writer = this.#socket.writable.getWriter();
    this.#stdin = new maybe_consumable_ns_exports.WritableStream({
      write: async (chunk) => {
        await this.#writer.write(AdbShellProtocolPacket.serialize({
          id: AdbShellProtocolId.Stdin,
          data: chunk
        }));
      }
    });
  }
  async resize(rows, cols) {
    await this.#writer.write(AdbShellProtocolPacket.serialize({
      id: AdbShellProtocolId.WindowSizeChange,
      // The "correct" format is `${rows}x${cols},${x_pixels}x${y_pixels}`
      // However, according to https://linux.die.net/man/4/tty_ioctl
      // `x_pixels` and `y_pixels` are unused, so always sending `0` should be fine.
      data: encodeUtf8(`${rows}x${cols},0x0\0`)
    }));
  }
  kill() {
    return this.#socket.close();
  }
};

// node_modules/@yume-chan/adb/esm/commands/subprocess/command.js
var DEFAULT_OPTIONS = {
  protocols: [AdbSubprocessShellProtocol, AdbSubprocessNoneProtocol]
};
var AdbSubprocess = class extends AdbCommandBase {
  async #createProtocol(mode, command, options) {
    const { protocols } = { ...DEFAULT_OPTIONS, ...options };
    let Constructor;
    for (const item of protocols) {
      if (await item.isSupported(this.adb)) {
        Constructor = item;
        break;
      }
    }
    if (!Constructor) {
      throw new Error("No specified protocol is supported by the device");
    }
    if (Array.isArray(command)) {
      command = command.join(" ");
    } else if (command === void 0) {
      command = "";
    }
    return await Constructor[mode](this.adb, command);
  }
  /**
   * Spawns an executable in PTY mode.
   *
   * Redirection mode is enough for most simple commands, but PTY mode is required for
   * commands that manipulate the terminal, such as `vi` and `less`.
   * @param command The command to run. If omitted, the default shell will be spawned.
   * @param options The options for creating the `AdbSubprocessProtocol`
   * @returns A new `AdbSubprocessProtocol` instance connecting to the spawned process.
   */
  shell(command, options) {
    return this.#createProtocol("pty", command, options);
  }
  /**
   * Spawns an executable and redirect the standard input/output stream.
   *
   * Redirection mode is enough for most simple commands, but PTY mode is required for
   * commands that manipulate the terminal, such as `vi` and `less`.
   * @param command The command to run, or an array of strings containing both command and args.
   * @param options The options for creating the `AdbSubprocessProtocol`
   * @returns A new `AdbSubprocessProtocol` instance connecting to the spawned process.
   */
  spawn(command, options) {
    return this.#createProtocol("raw", command, options);
  }
  /**
   * Spawns a new process, waits until it exits, and returns the entire output.
   * @param command The command to run
   * @param options The options for creating the `AdbSubprocessProtocol`
   * @returns The entire output of the command
   */
  async spawnAndWait(command, options) {
    const process = await this.spawn(command, options);
    const [stdout, stderr, exitCode] = await Promise.all([
      process.stdout.pipeThrough(new TextDecoderStream()).pipeThrough(new ConcatStringStream()),
      process.stderr.pipeThrough(new TextDecoderStream()).pipeThrough(new ConcatStringStream()),
      process.exit
    ]);
    return {
      stdout,
      stderr,
      exitCode
    };
  }
  /**
   * Spawns a new process, waits until it exits, and returns the entire output.
   * @param command The command to run
   * @returns The entire output of the command
   */
  async spawnAndWaitLegacy(command) {
    const { stdout } = await this.spawnAndWait(command, {
      protocols: [AdbSubprocessNoneProtocol]
    });
    return stdout;
  }
};

// node_modules/@yume-chan/adb/esm/commands/subprocess/utils.js
function escapeArg(s) {
  let result = "";
  result += `'`;
  let base = 0;
  while (true) {
    const found = s.indexOf(`'`, base);
    if (found === -1) {
      result += s.substring(base);
      break;
    }
    result += s.substring(base, found);
    result += String.raw`'\''`;
    base = found + 1;
  }
  result += `'`;
  return result;
}

// node_modules/@yume-chan/adb/esm/commands/sync/response.js
function encodeAsciiUnchecked(value) {
  const result = new Uint8Array(value.length);
  for (let i = 0; i < value.length; i += 1) {
    result[i] = value.charCodeAt(i);
  }
  return result;
}
// @__NO_SIDE_EFFECTS__
function adbSyncEncodeId(value) {
  const buffer2 = encodeAsciiUnchecked(value);
  return getUint32LittleEndian(buffer2, 0);
}
var AdbSyncResponseId = {
  Entry: /* @__PURE__ */ adbSyncEncodeId("DENT"),
  Entry2: /* @__PURE__ */ adbSyncEncodeId("DNT2"),
  Lstat: /* @__PURE__ */ adbSyncEncodeId("STAT"),
  Stat: /* @__PURE__ */ adbSyncEncodeId("STA2"),
  Lstat2: /* @__PURE__ */ adbSyncEncodeId("LST2"),
  Done: /* @__PURE__ */ adbSyncEncodeId("DONE"),
  Data: /* @__PURE__ */ adbSyncEncodeId("DATA"),
  Ok: /* @__PURE__ */ adbSyncEncodeId("OKAY"),
  Fail: /* @__PURE__ */ adbSyncEncodeId("FAIL")
};
var AdbSyncError = class extends Error {
};
var AdbSyncFailResponse = struct({ message: string(u32) }, {
  littleEndian: true,
  postDeserialize(value) {
    throw new AdbSyncError(value.message);
  }
});
async function adbSyncReadResponse(stream, id, type) {
  if (typeof id === "string") {
    id = /* @__PURE__ */ adbSyncEncodeId(id);
  }
  const buffer2 = await stream.readExactly(4);
  switch (getUint32LittleEndian(buffer2, 0)) {
    case AdbSyncResponseId.Fail:
      await AdbSyncFailResponse.deserialize(stream);
      throw new Error("Unreachable");
    case id:
      return await type.deserialize(stream);
    default:
      throw new Error(`Expected '${id}', but got '${decodeUtf8(buffer2)}'`);
  }
}
async function* adbSyncReadResponses(stream, id, type) {
  if (typeof id === "string") {
    id = /* @__PURE__ */ adbSyncEncodeId(id);
  }
  while (true) {
    const buffer2 = await stream.readExactly(4);
    switch (getUint32LittleEndian(buffer2, 0)) {
      case AdbSyncResponseId.Fail:
        await AdbSyncFailResponse.deserialize(stream);
        throw new Error("Unreachable");
      case AdbSyncResponseId.Done:
        await stream.readExactly(type.size);
        return;
      case id:
        yield await type.deserialize(stream);
        break;
      default:
        throw new Error(`Expected '${id}' or '${AdbSyncResponseId.Done}', but got '${decodeUtf8(buffer2)}'`);
    }
  }
}

// node_modules/@yume-chan/adb/esm/commands/sync/request.js
var AdbSyncRequestId = {
  List: adbSyncEncodeId("LIST"),
  ListV2: adbSyncEncodeId("LIS2"),
  Send: adbSyncEncodeId("SEND"),
  SendV2: adbSyncEncodeId("SND2"),
  Lstat: adbSyncEncodeId("STAT"),
  Stat: adbSyncEncodeId("STA2"),
  LstatV2: adbSyncEncodeId("LST2"),
  Data: adbSyncEncodeId("DATA"),
  Done: adbSyncEncodeId("DONE"),
  Receive: adbSyncEncodeId("RECV")
};
var AdbSyncNumberRequest = struct({ id: u32, arg: u32 }, { littleEndian: true });
async function adbSyncWriteRequest(writable, id, value) {
  if (typeof id === "string") {
    id = adbSyncEncodeId(id);
  }
  if (typeof value === "number") {
    await writable.write(AdbSyncNumberRequest.serialize({ id, arg: value }));
    return;
  }
  if (typeof value === "string") {
    value = encodeUtf8(value);
  }
  await writable.write(AdbSyncNumberRequest.serialize({ id, arg: value.length }));
  await writable.write(value);
}

// node_modules/@yume-chan/adb/esm/commands/sync/stat.js
var LinuxFileType = {
  Directory: 4,
  File: 8,
  Link: 10
};
var AdbSyncLstatResponse = struct({ mode: u32, size: u32, mtime: u32 }, {
  littleEndian: true,
  extra: {
    get type() {
      return this.mode >> 12;
    },
    get permission() {
      return this.mode & 4095;
    }
  },
  postDeserialize(value) {
    if (value.mode === 0 && value.size === 0 && value.mtime === 0) {
      throw new Error("lstat error");
    }
    return value;
  }
});
var AdbSyncStatErrorCode = {
  SUCCESS: 0,
  EACCES: 13,
  EEXIST: 17,
  EFAULT: 14,
  EFBIG: 27,
  EINTR: 4,
  EINVAL: 22,
  EIO: 5,
  EISDIR: 21,
  ELOOP: 40,
  EMFILE: 24,
  ENAMETOOLONG: 36,
  ENFILE: 23,
  ENOENT: 2,
  ENOMEM: 12,
  ENOSPC: 28,
  ENOTDIR: 20,
  EOVERFLOW: 75,
  EPERM: 1,
  EROFS: 30,
  ETXTBSY: 26
};
var AdbSyncStatErrorName = /* @__PURE__ */ (() => Object.fromEntries(Object.entries(AdbSyncStatErrorCode).map(([key, value]) => [
  value,
  key
])))();
var AdbSyncStatResponse = struct({
  error: u32(),
  dev: u64,
  ino: u64,
  mode: u32,
  nlink: u32,
  uid: u32,
  gid: u32,
  size: u64,
  atime: u64,
  mtime: u64,
  ctime: u64
}, {
  littleEndian: true,
  extra: {
    get type() {
      return this.mode >> 12;
    },
    get permission() {
      return this.mode & 4095;
    }
  },
  postDeserialize(value) {
    if (value.error) {
      throw new Error(AdbSyncStatErrorName[value.error]);
    }
    return value;
  }
});
async function adbSyncLstat(socket, path, v2) {
  const locked = await socket.lock();
  try {
    if (v2) {
      await adbSyncWriteRequest(locked, AdbSyncRequestId.LstatV2, path);
      return await adbSyncReadResponse(locked, AdbSyncResponseId.Lstat2, AdbSyncStatResponse);
    } else {
      await adbSyncWriteRequest(locked, AdbSyncRequestId.Lstat, path);
      const response = await adbSyncReadResponse(locked, AdbSyncResponseId.Lstat, AdbSyncLstatResponse);
      return {
        mode: response.mode,
        // Convert to `BigInt` to make it compatible with `AdbSyncStatResponse`
        size: BigInt(response.size),
        mtime: BigInt(response.mtime),
        get type() {
          return response.type;
        },
        get permission() {
          return response.permission;
        }
      };
    }
  } finally {
    locked.release();
  }
}
async function adbSyncStat(socket, path) {
  const locked = await socket.lock();
  try {
    await adbSyncWriteRequest(locked, AdbSyncRequestId.Stat, path);
    return await adbSyncReadResponse(locked, AdbSyncResponseId.Stat, AdbSyncStatResponse);
  } finally {
    locked.release();
  }
}

// node_modules/@yume-chan/adb/esm/commands/sync/list.js
var AdbSyncEntryResponse = /* @__PURE__ */ (() => struct({
  ...AdbSyncLstatResponse.fields,
  name: string(u32)
}, { littleEndian: true, extra: AdbSyncLstatResponse.extra }))();
var AdbSyncEntry2Response = /* @__PURE__ */ (() => struct({
  ...AdbSyncStatResponse.fields,
  name: string(u32)
}, { littleEndian: true, extra: AdbSyncStatResponse.extra }))();
async function* adbSyncOpenDirV2(socket, path) {
  const locked = await socket.lock();
  try {
    await adbSyncWriteRequest(locked, AdbSyncRequestId.ListV2, path);
    for await (const item of adbSyncReadResponses(locked, AdbSyncResponseId.Entry2, AdbSyncEntry2Response)) {
      if (item.error !== AdbSyncStatErrorCode.SUCCESS) {
        continue;
      }
      yield item;
    }
  } finally {
    locked.release();
  }
}
async function* adbSyncOpenDirV1(socket, path) {
  const locked = await socket.lock();
  try {
    await adbSyncWriteRequest(locked, AdbSyncRequestId.List, path);
    for await (const item of adbSyncReadResponses(locked, AdbSyncResponseId.Entry, AdbSyncEntryResponse)) {
      yield item;
    }
  } finally {
    locked.release();
  }
}
async function* adbSyncOpenDir(socket, path, v2) {
  if (v2) {
    yield* adbSyncOpenDirV2(socket, path);
  } else {
    for await (const item of adbSyncOpenDirV1(socket, path)) {
      yield {
        mode: item.mode,
        size: BigInt(item.size),
        mtime: BigInt(item.mtime),
        get type() {
          return item.type;
        },
        get permission() {
          return item.permission;
        },
        name: item.name
      };
    }
  }
}

// node_modules/@yume-chan/adb/esm/commands/sync/pull.js
var AdbSyncDataResponse = struct({ data: buffer(u32) }, { littleEndian: true });
async function* adbSyncPullGenerator(socket, path) {
  const locked = await socket.lock();
  let done = false;
  try {
    await adbSyncWriteRequest(locked, AdbSyncRequestId.Receive, path);
    for await (const packet of adbSyncReadResponses(locked, AdbSyncResponseId.Data, AdbSyncDataResponse)) {
      yield packet.data;
    }
    done = true;
  } catch (e) {
    done = true;
    throw e;
  } finally {
    if (!done) {
      for await (const packet of adbSyncReadResponses(locked, AdbSyncResponseId.Data, AdbSyncDataResponse)) {
        void packet;
      }
    }
    locked.release();
  }
}
function adbSyncPull(socket, path) {
  return new PushReadableStream(async (controller) => {
    for await (const data of adbSyncPullGenerator(socket, path)) {
      await controller.enqueue(data);
    }
  });
}

// node_modules/@yume-chan/adb/esm/commands/sync/push.js
var ADB_SYNC_MAX_PACKET_SIZE = 64 * 1024;
var AdbSyncOkResponse = struct({ unused: u32 }, { littleEndian: true });
async function pipeFileData(locked, file, packetSize, mtime) {
  const abortController = new AbortController();
  file.pipeThrough(new DistributionStream(packetSize, true)).pipeTo(new maybe_consumable_ns_exports.WritableStream({
    write(chunk) {
      return adbSyncWriteRequest(locked, AdbSyncRequestId.Data, chunk);
    }
  }), { signal: abortController.signal }).then(async () => {
    await adbSyncWriteRequest(locked, AdbSyncRequestId.Done, mtime);
    await locked.flush();
  }, NOOP2);
  await adbSyncReadResponse(locked, AdbSyncResponseId.Ok, AdbSyncOkResponse).catch((e) => {
    abortController.abort();
    throw e;
  });
}
async function adbSyncPushV1({ socket, filename, file, type = LinuxFileType.File, permission = 438, mtime = Date.now() / 1e3 | 0, packetSize = ADB_SYNC_MAX_PACKET_SIZE }) {
  const locked = await socket.lock();
  try {
    const mode = type << 12 | permission;
    const pathAndMode = `${filename},${mode.toString()}`;
    await adbSyncWriteRequest(locked, AdbSyncRequestId.Send, pathAndMode);
    await pipeFileData(locked, file, packetSize, mtime);
  } finally {
    locked.release();
  }
}
var AdbSyncSendV2Flags = {
  None: 0,
  Brotli: 1,
  /**
   * 2
   */
  Lz4: 1 << 1,
  /**
   * 4
   */
  Zstd: 1 << 2,
  DryRun: 2147483648
};
var AdbSyncSendV2Request = struct({ id: u32, mode: u32, flags: u32() }, { littleEndian: true });
async function adbSyncPushV2({ socket, filename, file, type = LinuxFileType.File, permission = 438, mtime = Date.now() / 1e3 | 0, packetSize = ADB_SYNC_MAX_PACKET_SIZE, dryRun = false }) {
  const locked = await socket.lock();
  try {
    await adbSyncWriteRequest(locked, AdbSyncRequestId.SendV2, filename);
    const mode = type << 12 | permission;
    let flags = AdbSyncSendV2Flags.None;
    if (dryRun) {
      flags |= AdbSyncSendV2Flags.DryRun;
    }
    await locked.write(AdbSyncSendV2Request.serialize({
      id: AdbSyncRequestId.SendV2,
      mode,
      flags
    }));
    await pipeFileData(locked, file, packetSize, mtime);
  } finally {
    locked.release();
  }
}
function adbSyncPush(options) {
  if (options.v2) {
    return adbSyncPushV2(options);
  }
  if (options.dryRun) {
    throw new Error("dryRun is not supported in v1");
  }
  return adbSyncPushV1(options);
}

// node_modules/@yume-chan/adb/esm/commands/sync/socket.js
var AdbSyncSocketLocked = class {
  #writer;
  #readable;
  #socketLock;
  #writeLock = new AutoResetEvent();
  #combiner;
  get position() {
    return this.#readable.position;
  }
  constructor(writer, readable, bufferSize, lock) {
    this.#writer = writer;
    this.#readable = readable;
    this.#socketLock = lock;
    this.#combiner = new BufferCombiner(bufferSize);
  }
  #write(buffer2) {
    return Consumable.WritableStream.write(this.#writer, buffer2);
  }
  async flush() {
    try {
      await this.#writeLock.wait();
      const buffer2 = this.#combiner.flush();
      if (buffer2) {
        await this.#write(buffer2);
      }
    } finally {
      this.#writeLock.notifyOne();
    }
  }
  async write(data) {
    try {
      await this.#writeLock.wait();
      for (const buffer2 of this.#combiner.push(data)) {
        await this.#write(buffer2);
      }
    } finally {
      this.#writeLock.notifyOne();
    }
  }
  async readExactly(length) {
    await this.flush();
    return await this.#readable.readExactly(length);
  }
  release() {
    this.#combiner.flush();
    this.#socketLock.notifyOne();
  }
  async close() {
    await this.#readable.cancel();
  }
};
var AdbSyncSocket = class {
  #lock = new AutoResetEvent();
  #socket;
  #locked;
  constructor(socket, bufferSize) {
    this.#socket = socket;
    this.#locked = new AdbSyncSocketLocked(socket.writable.getWriter(), new BufferedReadableStream(socket.readable), bufferSize, this.#lock);
  }
  async lock() {
    await this.#lock.wait();
    return this.#locked;
  }
  async close() {
    await this.#locked.close();
    await this.#socket.close();
  }
};

// node_modules/@yume-chan/adb/esm/commands/sync/sync.js
function dirname(path) {
  const end = path.lastIndexOf("/");
  if (end === -1) {
    throw new Error(`Invalid path`);
  }
  if (end === 0) {
    return "/";
  }
  return path.substring(0, end);
}
var AdbSync = class {
  _adb;
  _socket;
  #supportsStat;
  #supportsListV2;
  #fixedPushMkdir;
  #supportsSendReceiveV2;
  #needPushMkdirWorkaround;
  get supportsStat() {
    return this.#supportsStat;
  }
  get supportsListV2() {
    return this.#supportsListV2;
  }
  get fixedPushMkdir() {
    return this.#fixedPushMkdir;
  }
  get supportsSendReceiveV2() {
    return this.#supportsSendReceiveV2;
  }
  get needPushMkdirWorkaround() {
    return this.#needPushMkdirWorkaround;
  }
  constructor(adb2, socket) {
    this._adb = adb2;
    this._socket = new AdbSyncSocket(socket, adb2.maxPayloadSize);
    this.#supportsStat = adb2.canUseFeature(AdbFeature.StatV2);
    this.#supportsListV2 = adb2.canUseFeature(AdbFeature.ListV2);
    this.#fixedPushMkdir = adb2.canUseFeature(AdbFeature.FixedPushMkdir);
    this.#supportsSendReceiveV2 = adb2.canUseFeature(AdbFeature.SendReceiveV2);
    this.#needPushMkdirWorkaround = this._adb.canUseFeature(AdbFeature.ShellV2) && !this.fixedPushMkdir;
  }
  /**
   * Gets information of a file or folder.
   *
   * If `path` points to a symbolic link, the returned information is about the link itself (with `type` being `LinuxFileType.Link`).
   */
  async lstat(path) {
    return await adbSyncLstat(this._socket, path, this.#supportsStat);
  }
  /**
   * Gets the information of a file or folder.
   *
   * If `path` points to a symbolic link, it will be resolved and the returned information is about the target (with `type` being `LinuxFileType.File` or `LinuxFileType.Directory`).
   */
  async stat(path) {
    if (!this.#supportsStat) {
      throw new Error("Not supported");
    }
    return await adbSyncStat(this._socket, path);
  }
  /**
   * Checks if `path` is a directory, or a symbolic link to a directory.
   *
   * This uses `lstat` internally, thus works on all Android versions.
   */
  async isDirectory(path) {
    try {
      await this.lstat(path + "/");
      return true;
    } catch {
      return false;
    }
  }
  opendir(path) {
    return adbSyncOpenDir(this._socket, path, this.supportsListV2);
  }
  async readdir(path) {
    const results = [];
    for await (const entry of this.opendir(path)) {
      results.push(entry);
    }
    return results;
  }
  /**
   * Reads the content of a file on device.
   *
   * @param filename The full path of the file on device to read.
   * @returns A `ReadableStream` that contains the file content.
   */
  read(filename) {
    return adbSyncPull(this._socket, filename);
  }
  /**
   * Writes a file on device. If the file name already exists, it will be overwritten.
   *
   * @param options The content and options of the file to write.
   */
  async write(options) {
    if (this.needPushMkdirWorkaround) {
      await this._adb.subprocess.spawnAndWait([
        "mkdir",
        "-p",
        escapeArg(dirname(options.filename))
      ]);
    }
    await adbSyncPush({
      v2: this.supportsSendReceiveV2,
      socket: this._socket,
      ...options
    });
  }
  lockSocket() {
    return this._socket.lock();
  }
  dispose() {
    return this._socket.close();
  }
};

// node_modules/@yume-chan/adb/esm/commands/tcpip.js
function parsePort(value) {
  if (!value || value === "0") {
    return void 0;
  }
  return Number.parseInt(value, 10);
}
var AdbTcpIpCommand = class extends AdbCommandBase {
  async getListenAddresses() {
    const serviceListenAddresses = await this.adb.getProp("service.adb.listen_addrs");
    const servicePort = await this.adb.getProp("service.adb.tcp.port");
    const persistPort = await this.adb.getProp("persist.adb.tcp.port");
    return {
      serviceListenAddresses: serviceListenAddresses != "" ? serviceListenAddresses.split(",") : [],
      servicePort: parsePort(servicePort),
      persistPort: parsePort(persistPort)
    };
  }
  async setPort(port) {
    if (port <= 0) {
      throw new TypeError(`Invalid port ${port}`);
    }
    const output = await this.adb.createSocketAndWait(`tcpip:${port}`);
    if (output !== `restarting in TCP mode port: ${port}
`) {
      throw new Error(output);
    }
    return output;
  }
  async disable() {
    const output = await this.adb.createSocketAndWait("usb:");
    if (output !== "restarting in USB mode\n") {
      throw new Error(output);
    }
    return output;
  }
};

// node_modules/@yume-chan/adb/esm/adb.js
var Adb = class {
  transport;
  get serial() {
    return this.transport.serial;
  }
  get maxPayloadSize() {
    return this.transport.maxPayloadSize;
  }
  get banner() {
    return this.transport.banner;
  }
  get disconnected() {
    return this.transport.disconnected;
  }
  get clientFeatures() {
    return this.transport.clientFeatures;
  }
  get deviceFeatures() {
    return this.banner.features;
  }
  subprocess;
  power;
  reverse;
  tcpip;
  constructor(transport) {
    this.transport = transport;
    this.subprocess = new AdbSubprocess(this);
    this.power = new AdbPower(this);
    this.reverse = new AdbReverseCommand(this);
    this.tcpip = new AdbTcpIpCommand(this);
  }
  canUseFeature(feature) {
    return this.clientFeatures.includes(feature) && this.deviceFeatures.includes(feature);
  }
  /**
   * Creates a new ADB Socket to the specified service or socket address.
   */
  async createSocket(service) {
    return this.transport.connect(service);
  }
  async createSocketAndWait(service) {
    const socket = await this.createSocket(service);
    return await socket.readable.pipeThrough(new TextDecoderStream()).pipeThrough(new ConcatStringStream());
  }
  async getProp(key) {
    const stdout = await this.subprocess.spawnAndWaitLegacy([
      "getprop",
      key
    ]);
    return stdout.trim();
  }
  async rm(filenames, options) {
    const args = ["rm"];
    if (options?.recursive) {
      args.push("-r");
    }
    if (options?.force) {
      args.push("-f");
    }
    if (Array.isArray(filenames)) {
      for (const filename of filenames) {
        args.push(escapeArg(filename));
      }
    } else {
      args.push(escapeArg(filenames));
    }
    args.push("</dev/null");
    const stdout = await this.subprocess.spawnAndWaitLegacy(args);
    return stdout;
  }
  async sync() {
    const socket = await this.createSocket("sync:");
    return new AdbSync(this, socket);
  }
  async framebuffer() {
    return framebuffer(this);
  }
  async close() {
    await this.transport.close();
  }
};

// node_modules/@yume-chan/adb/esm/banner.js
var AdbBannerKey = {
  Product: "ro.product.name",
  Model: "ro.product.model",
  Device: "ro.product.device",
  Features: "features"
};
var AdbBanner = class _AdbBanner {
  static parse(banner) {
    let product;
    let model;
    let device;
    let features = [];
    const pieces = banner.split("::");
    if (pieces.length > 1) {
      const props = pieces[1];
      for (const prop of props.split(";")) {
        if (!prop) {
          continue;
        }
        const keyValue = prop.split("=");
        if (keyValue.length !== 2) {
          continue;
        }
        const [key, value] = keyValue;
        switch (key) {
          case AdbBannerKey.Product:
            product = value;
            break;
          case AdbBannerKey.Model:
            model = value;
            break;
          case AdbBannerKey.Device:
            device = value;
            break;
          case AdbBannerKey.Features:
            features = value.split(",");
            break;
        }
      }
    }
    return new _AdbBanner(product, model, device, features);
  }
  #product;
  get product() {
    return this.#product;
  }
  #model;
  get model() {
    return this.#model;
  }
  #device;
  get device() {
    return this.#device;
  }
  #features = [];
  get features() {
    return this.#features;
  }
  constructor(product, model, device, features) {
    this.#product = product;
    this.#model = model;
    this.#device = device;
    this.#features = features;
  }
};

// node_modules/@yume-chan/adb/esm/daemon/crypto.js
function getBigUint(array, byteOffset, length) {
  let result = 0n;
  for (let i = byteOffset; i < byteOffset + length; i += 8) {
    result <<= 64n;
    const value = getUint64BigEndian(array, i);
    result |= value;
  }
  return result;
}
function setBigUint(array, byteOffset, length, value, littleEndian) {
  if (littleEndian) {
    while (value > 0n) {
      setInt64LittleEndian(array, byteOffset, value);
      byteOffset += 8;
      value >>= 64n;
    }
  } else {
    let position = byteOffset + length - 8;
    while (value > 0n) {
      setInt64BigEndian(array, position, value);
      position -= 8;
      value >>= 64n;
    }
  }
}
var RsaPrivateKeyNOffset = 38;
var RsaPrivateKeyNLength = 2048 / 8;
var RsaPrivateKeyDOffset = 303;
var RsaPrivateKeyDLength = 2048 / 8;
function rsaParsePrivateKey(key) {
  const n = getBigUint(key, RsaPrivateKeyNOffset, RsaPrivateKeyNLength);
  const d = getBigUint(key, RsaPrivateKeyDOffset, RsaPrivateKeyDLength);
  return [n, d];
}
function nonNegativeMod(m, d) {
  const r = m % d;
  if (r > 0) {
    return r;
  }
  return r + (d > 0 ? d : -d);
}
function modInverse(a, m) {
  a = nonNegativeMod(a, m);
  if (!a || m < 2) {
    return NaN;
  }
  const s = [];
  let b = m;
  while (b) {
    [a, b] = [b, a % b];
    s.push({ a, b });
  }
  if (a !== 1) {
    return NaN;
  }
  let x = 1;
  let y = 0;
  for (let i = s.length - 2; i >= 0; i -= 1) {
    [x, y] = [y, x - y * Math.floor(s[i].a / s[i].b)];
  }
  return nonNegativeMod(y, m);
}
var ModulusLengthInBytes = 2048 / 8;
var ModulusLengthInWords = ModulusLengthInBytes / 4;
function adbGetPublicKeySize() {
  return 4 + 4 + ModulusLengthInBytes + ModulusLengthInBytes + 4;
}
function adbGeneratePublicKey(privateKey, output) {
  let outputType;
  const outputLength = adbGetPublicKeySize();
  if (!output) {
    output = new Uint8Array(outputLength);
    outputType = "Uint8Array";
  } else {
    if (output.length < outputLength) {
      throw new TypeError("output buffer is too small");
    }
    outputType = "number";
  }
  const outputView = new DataView(output.buffer, output.byteOffset, output.length);
  let outputOffset = 0;
  outputView.setUint32(outputOffset, ModulusLengthInWords, true);
  outputOffset += 4;
  const [n] = rsaParsePrivateKey(privateKey);
  const n0inv = -modInverse(Number(n % 2n ** 32n), 2 ** 32);
  outputView.setInt32(outputOffset, n0inv, true);
  outputOffset += 4;
  setBigUint(output, outputOffset, ModulusLengthInBytes, n, true);
  outputOffset += ModulusLengthInBytes;
  const rr = 2n ** 4096n % n;
  setBigUint(output, outputOffset, ModulusLengthInBytes, rr, true);
  outputOffset += ModulusLengthInBytes;
  outputView.setUint32(outputOffset, 65537, true);
  outputOffset += 4;
  if (outputType === "Uint8Array") {
    return output;
  } else {
    return outputLength;
  }
}
function powMod(base, exponent, modulus) {
  if (modulus === 1n) {
    return 0n;
  }
  let r = 1n;
  base = base % modulus;
  while (exponent > 0n) {
    if (BigInt.asUintN(1, exponent) === 1n) {
      r = r * base % modulus;
    }
    base = base * base % modulus;
    exponent >>= 1n;
  }
  return r;
}
var SHA1_DIGEST_LENGTH = 20;
var ASN1_SEQUENCE = 48;
var ASN1_OCTET_STRING = 4;
var ASN1_NULL = 5;
var ASN1_OID = 6;
var SHA1_DIGEST_INFO = new Uint8Array([
  ASN1_SEQUENCE,
  13 + SHA1_DIGEST_LENGTH,
  ASN1_SEQUENCE,
  9,
  // SHA-1 (1 3 14 3 2 26)
  ASN1_OID,
  5,
  1 * 40 + 3,
  14,
  3,
  2,
  26,
  ASN1_NULL,
  0,
  ASN1_OCTET_STRING,
  SHA1_DIGEST_LENGTH
]);
function rsaSign(privateKey, data) {
  const [n, d] = rsaParsePrivateKey(privateKey);
  const padded = new Uint8Array(256);
  let index = 0;
  padded[index] = 0;
  index += 1;
  padded[index] = 1;
  index += 1;
  const fillLength = padded.length - SHA1_DIGEST_INFO.length - data.length - 1;
  while (index < fillLength) {
    padded[index] = 255;
    index += 1;
  }
  padded[index] = 0;
  index += 1;
  padded.set(SHA1_DIGEST_INFO, index);
  index += SHA1_DIGEST_INFO.length;
  padded.set(data, index);
  const signature = powMod(getBigUint(padded, 0, padded.length), d, n);
  setBigUint(padded, 0, padded.length, signature, false);
  return padded;
}

// node_modules/@yume-chan/adb/esm/daemon/packet.js
var AdbCommand = {
  Auth: 1213486401,
  // 'AUTH'
  Close: 1163086915,
  // 'CLSE'
  Connect: 1314410051,
  // 'CNXN'
  Okay: 1497451343,
  // 'OKAY'
  Open: 1313165391,
  // 'OPEN'
  Write: 1163154007
  // 'WRTE'
};
var AdbPacketHeader = struct({
  command: u32,
  arg0: u32,
  arg1: u32,
  payloadLength: u32,
  checksum: u32,
  magic: s32
}, { littleEndian: true });
var AdbPacket = struct(
  /* @__PURE__ */ (() => ({
    ...AdbPacketHeader.fields,
    payload: buffer("payloadLength")
  }))(),
  { littleEndian: true }
);
function calculateChecksum(payload) {
  return payload.reduce((result, item) => result + item, 0);
}
var AdbPacketSerializeStream = class extends TransformStream {
  constructor() {
    const headerBuffer = new Uint8Array(AdbPacketHeader.size);
    super({
      transform: async (chunk, controller) => {
        await chunk.tryConsume(async (chunk2) => {
          const init = chunk2;
          init.payloadLength = init.payload.length;
          AdbPacketHeader.serialize(init, headerBuffer);
          await Consumable.ReadableStream.enqueue(controller, headerBuffer);
          if (init.payloadLength) {
            await Consumable.ReadableStream.enqueue(controller, init.payload);
          }
        });
      }
    });
  }
};

// node_modules/@yume-chan/adb/esm/daemon/auth.js
var AdbAuthType = {
  Token: 1,
  Signature: 2,
  PublicKey: 3
};
var AdbSignatureAuthenticator = async function* (credentialStore, getNextRequest) {
  for await (const key of credentialStore.iterateKeys()) {
    const packet = await getNextRequest();
    if (packet.arg0 !== AdbAuthType.Token) {
      return;
    }
    const signature = rsaSign(key.buffer, packet.payload);
    yield {
      command: AdbCommand.Auth,
      arg0: AdbAuthType.Signature,
      arg1: 0,
      payload: signature
    };
  }
};
var AdbPublicKeyAuthenticator = async function* (credentialStore, getNextRequest) {
  const packet = await getNextRequest();
  if (packet.arg0 !== AdbAuthType.Token) {
    return;
  }
  let privateKey;
  for await (const key of credentialStore.iterateKeys()) {
    privateKey = key;
    break;
  }
  if (!privateKey) {
    privateKey = await credentialStore.generateKey();
  }
  const publicKeyLength = adbGetPublicKeySize();
  const [publicKeyBase64Length] = calculateBase64EncodedLength(publicKeyLength);
  const nameBuffer = privateKey.name?.length ? encodeUtf8(privateKey.name) : EmptyUint8Array;
  const publicKeyBuffer = new Uint8Array(publicKeyBase64Length + (nameBuffer.length ? nameBuffer.length + 1 : 0) + // Space character + name
  1);
  adbGeneratePublicKey(privateKey.buffer, publicKeyBuffer);
  encodeBase64(publicKeyBuffer.subarray(0, publicKeyLength), publicKeyBuffer);
  if (nameBuffer.length) {
    publicKeyBuffer[publicKeyBase64Length] = 32;
    publicKeyBuffer.set(nameBuffer, publicKeyBase64Length + 1);
  }
  yield {
    command: AdbCommand.Auth,
    arg0: AdbAuthType.PublicKey,
    arg1: 0,
    payload: publicKeyBuffer
  };
};
var ADB_DEFAULT_AUTHENTICATORS = [
  AdbSignatureAuthenticator,
  AdbPublicKeyAuthenticator
];
var AdbAuthenticationProcessor = class {
  authenticators;
  #credentialStore;
  #pendingRequest = new PromiseResolver();
  #iterator;
  constructor(authenticators, credentialStore) {
    this.authenticators = authenticators;
    this.#credentialStore = credentialStore;
  }
  #getNextRequest = () => {
    return this.#pendingRequest.promise;
  };
  async *#invokeAuthenticator() {
    for (const authenticator of this.authenticators) {
      for await (const packet of authenticator(this.#credentialStore, this.#getNextRequest)) {
        this.#pendingRequest = new PromiseResolver();
        yield packet;
      }
    }
  }
  async process(packet) {
    if (!this.#iterator) {
      this.#iterator = this.#invokeAuthenticator();
    }
    this.#pendingRequest.resolve(packet);
    const result = await this.#iterator.next();
    if (result.done) {
      throw new Error("No authenticator can handle the request");
    }
    return result.value;
  }
  dispose() {
    void this.#iterator?.return?.();
  }
};

// node_modules/@yume-chan/adb/esm/daemon/socket.js
var AdbDaemonSocketController = class {
  #dispatcher;
  localId;
  remoteId;
  localCreated;
  service;
  #readable;
  #readableController;
  get readable() {
    return this.#readable;
  }
  #writableController;
  writable;
  #closed = false;
  #closedPromise = new PromiseResolver();
  get closed() {
    return this.#closedPromise.promise;
  }
  #socket;
  get socket() {
    return this.#socket;
  }
  #availableWriteBytesChanged;
  /**
   * When delayed ack is disabled, returns `Infinity` if the socket is ready to write
   * (exactly one packet can be written no matter how large it is), or `-1` if the socket
   * is waiting for ack message.
   *
   * When delayed ack is enabled, returns a non-negative finite number indicates the number of
   * bytes that can be written to the socket before waiting for ack message.
   */
  #availableWriteBytes = 0;
  constructor(options) {
    this.#dispatcher = options.dispatcher;
    this.localId = options.localId;
    this.remoteId = options.remoteId;
    this.localCreated = options.localCreated;
    this.service = options.service;
    this.#readable = new PushReadableStream((controller) => {
      this.#readableController = controller;
    });
    this.writable = new maybe_consumable_ns_exports.WritableStream({
      start: (controller) => {
        this.#writableController = controller;
        controller.signal.addEventListener("abort", () => {
          this.#availableWriteBytesChanged?.reject(controller.signal.reason);
        });
      },
      write: async (data) => {
        const size = data.length;
        const chunkSize = this.#dispatcher.options.maxPayloadSize;
        for (let start = 0, end = chunkSize; start < size; start = end, end += chunkSize) {
          const chunk = data.subarray(start, end);
          await this.#writeChunk(chunk);
        }
      }
    });
    this.#socket = new AdbDaemonSocket(this);
    this.#availableWriteBytes = options.availableWriteBytes;
  }
  async #writeChunk(data) {
    const length = data.length;
    while (this.#availableWriteBytes < length) {
      const resolver = new PromiseResolver();
      this.#availableWriteBytesChanged = resolver;
      await resolver.promise;
    }
    if (this.#availableWriteBytes === Infinity) {
      this.#availableWriteBytes = -1;
    } else {
      this.#availableWriteBytes -= length;
    }
    await this.#dispatcher.sendPacket(AdbCommand.Write, this.localId, this.remoteId, data);
  }
  async enqueue(data) {
    await this.#readableController.enqueue(data);
  }
  ack(bytes) {
    this.#availableWriteBytes += bytes;
    this.#availableWriteBytesChanged?.resolve();
  }
  async close() {
    if (this.#closed) {
      return;
    }
    this.#closed = true;
    this.#availableWriteBytesChanged?.reject(new Error("Socket closed"));
    try {
      this.#writableController.error(new Error("Socket closed"));
    } catch {
    }
    await this.#dispatcher.sendPacket(AdbCommand.Close, this.localId, this.remoteId, EmptyUint8Array);
  }
  dispose() {
    this.#readableController.close();
    this.#closedPromise.resolve();
  }
};
var AdbDaemonSocket = class {
  #controller;
  get localId() {
    return this.#controller.localId;
  }
  get remoteId() {
    return this.#controller.remoteId;
  }
  get localCreated() {
    return this.#controller.localCreated;
  }
  get service() {
    return this.#controller.service;
  }
  get readable() {
    return this.#controller.readable;
  }
  get writable() {
    return this.#controller.writable;
  }
  get closed() {
    return this.#controller.closed;
  }
  constructor(controller) {
    this.#controller = controller;
  }
  close() {
    return this.#controller.close();
  }
};

// node_modules/@yume-chan/adb/esm/daemon/dispatcher.js
var AdbPacketDispatcher = class {
  // ADB socket id starts from 1
  // (0 means open failed)
  #initializers = new AsyncOperationManager(1);
  /**
   * Socket local ID to the socket controller.
   */
  #sockets = /* @__PURE__ */ new Map();
  #writer;
  options;
  #closed = false;
  #disconnected = new PromiseResolver();
  get disconnected() {
    return this.#disconnected.promise;
  }
  #incomingSocketHandlers = /* @__PURE__ */ new Map();
  #readAbortController = new AbortController();
  constructor(connection2, options) {
    this.options = options;
    if (this.options.initialDelayedAckBytes < 0) {
      this.options.initialDelayedAckBytes = 0;
    }
    connection2.readable.pipeTo(new WritableStream({
      write: async (packet) => {
        switch (packet.command) {
          case AdbCommand.Close:
            await this.#handleClose(packet);
            break;
          case AdbCommand.Okay:
            this.#handleOkay(packet);
            break;
          case AdbCommand.Open:
            await this.#handleOpen(packet);
            break;
          case AdbCommand.Write:
            await this.#handleWrite(packet);
            break;
          default:
            throw new Error(`Unknown command: ${packet.command.toString(16)}`);
        }
      }
    }), {
      preventCancel: options.preserveConnection ?? false,
      signal: this.#readAbortController.signal
    }).then(() => {
      this.#dispose();
    }, (e) => {
      if (!this.#closed) {
        this.#disconnected.reject(e);
      }
      this.#dispose();
    });
    this.#writer = connection2.writable.getWriter();
  }
  async #handleClose(packet) {
    if (packet.arg0 === 0 && this.#initializers.reject(packet.arg1, new Error("Socket open failed"))) {
      return;
    }
    const socket = this.#sockets.get(packet.arg1);
    if (socket) {
      await socket.close();
      socket.dispose();
      this.#sockets.delete(packet.arg1);
      return;
    }
  }
  #handleOkay(packet) {
    let ackBytes;
    if (this.options.initialDelayedAckBytes !== 0) {
      if (packet.payload.length !== 4) {
        throw new Error("Invalid OKAY packet. Payload size should be 4");
      }
      ackBytes = getUint32LittleEndian(packet.payload, 0);
    } else {
      if (packet.payload.length !== 0) {
        throw new Error("Invalid OKAY packet. Payload size should be 0");
      }
      ackBytes = Infinity;
    }
    if (this.#initializers.resolve(packet.arg1, {
      remoteId: packet.arg0,
      availableWriteBytes: ackBytes
    })) {
      return;
    }
    const socket = this.#sockets.get(packet.arg1);
    if (socket) {
      socket.ack(ackBytes);
      return;
    }
    void this.sendPacket(AdbCommand.Close, packet.arg1, packet.arg0, EmptyUint8Array);
  }
  #sendOkay(localId, remoteId, ackBytes) {
    let payload;
    if (this.options.initialDelayedAckBytes !== 0) {
      payload = new Uint8Array(4);
      setUint32LittleEndian(payload, 0, ackBytes);
    } else {
      payload = EmptyUint8Array;
    }
    return this.sendPacket(AdbCommand.Okay, localId, remoteId, payload);
  }
  async #handleOpen(packet) {
    const [localId] = this.#initializers.add();
    this.#initializers.resolve(localId, void 0);
    const remoteId = packet.arg0;
    let availableWriteBytes = packet.arg1;
    let service = decodeUtf8(packet.payload);
    if (service.endsWith("\0")) {
      service = service.substring(0, service.length - 1);
    }
    if (this.options.initialDelayedAckBytes === 0) {
      if (availableWriteBytes !== 0) {
        throw new Error("Invalid OPEN packet. arg1 should be 0");
      }
      availableWriteBytes = Infinity;
    } else {
      if (availableWriteBytes === 0) {
        throw new Error("Invalid OPEN packet. arg1 should be greater than 0");
      }
    }
    const handler = this.#incomingSocketHandlers.get(service);
    if (!handler) {
      await this.sendPacket(AdbCommand.Close, 0, remoteId, EmptyUint8Array);
      return;
    }
    const controller = new AdbDaemonSocketController({
      dispatcher: this,
      localId,
      remoteId,
      localCreated: false,
      service,
      availableWriteBytes
    });
    try {
      await handler(controller.socket);
      this.#sockets.set(localId, controller);
      await this.#sendOkay(localId, remoteId, this.options.initialDelayedAckBytes);
    } catch {
      await this.sendPacket(AdbCommand.Close, 0, remoteId, EmptyUint8Array);
    }
  }
  async #handleWrite(packet) {
    const socket = this.#sockets.get(packet.arg1);
    if (!socket) {
      throw new Error(`Unknown local socket id: ${packet.arg1}`);
    }
    let handled = false;
    const promises = [
      (async () => {
        await socket.enqueue(packet.payload);
        await this.#sendOkay(packet.arg1, packet.arg0, packet.payload.length);
        handled = true;
      })()
    ];
    if (this.options.readTimeLimit) {
      promises.push((async () => {
        await delay(this.options.readTimeLimit);
        if (!handled) {
          throw new Error(`readable of \`${socket.service}\` has stalled for ${this.options.readTimeLimit} milliseconds`);
        }
      })());
    }
    await Promise.race(promises);
  }
  async createSocket(service) {
    if (this.options.appendNullToServiceString) {
      service += "\0";
    }
    const [localId, initializer] = this.#initializers.add();
    await this.sendPacket(AdbCommand.Open, localId, this.options.initialDelayedAckBytes, service);
    const { remoteId, availableWriteBytes } = await initializer;
    const controller = new AdbDaemonSocketController({
      dispatcher: this,
      localId,
      remoteId,
      localCreated: true,
      service,
      availableWriteBytes
    });
    this.#sockets.set(localId, controller);
    return controller.socket;
  }
  addReverseTunnel(service, handler) {
    this.#incomingSocketHandlers.set(service, handler);
  }
  removeReverseTunnel(address) {
    this.#incomingSocketHandlers.delete(address);
  }
  clearReverseTunnels() {
    this.#incomingSocketHandlers.clear();
  }
  async sendPacket(command, arg0, arg1, payload) {
    if (typeof payload === "string") {
      payload = encodeUtf8(payload);
    }
    if (payload.length > this.options.maxPayloadSize) {
      throw new TypeError("payload too large");
    }
    await Consumable.WritableStream.write(this.#writer, {
      command,
      arg0,
      arg1,
      payload,
      checksum: this.options.calculateChecksum ? calculateChecksum(payload) : 0,
      magic: command ^ 4294967295
    });
  }
  async close() {
    await Promise.all(Array.from(this.#sockets.values(), (socket) => socket.close()));
    this.#closed = true;
    this.#readAbortController.abort();
    if (this.options.preserveConnection) {
      this.#writer.releaseLock();
    } else {
      await this.#writer.close();
    }
  }
  #dispose() {
    for (const socket of this.#sockets.values()) {
      socket.dispose();
    }
    this.#disconnected.resolve();
  }
};

// node_modules/@yume-chan/adb/esm/daemon/transport.js
var ADB_DAEMON_VERSION_OMIT_CHECKSUM = 16777217;
var ADB_DAEMON_DEFAULT_FEATURES = /* @__PURE__ */ (() => [
  AdbFeature.ShellV2,
  AdbFeature.Cmd,
  AdbFeature.StatV2,
  AdbFeature.ListV2,
  AdbFeature.FixedPushMkdir,
  "apex",
  AdbFeature.Abb,
  // only tells the client the symlink timestamp issue in `adb push --sync` has been fixed.
  // No special handling required.
  "fixed_push_symlink_timestamp",
  AdbFeature.AbbExec,
  "remount_shell",
  "track_app",
  AdbFeature.SendReceiveV2,
  "sendrecv_v2_brotli",
  "sendrecv_v2_lz4",
  "sendrecv_v2_zstd",
  "sendrecv_v2_dry_run_send",
  AdbFeature.DelayedAck
])();
var ADB_DAEMON_DEFAULT_INITIAL_PAYLOAD_SIZE = 32 * 1024 * 1024;
var AdbDaemonTransport = class _AdbDaemonTransport {
  /**
   * Authenticate with the ADB Daemon and create a new transport.
   */
  static async authenticate({ serial, connection: connection2, credentialStore, authenticators = ADB_DEFAULT_AUTHENTICATORS, features = ADB_DAEMON_DEFAULT_FEATURES, initialDelayedAckBytes = ADB_DAEMON_DEFAULT_INITIAL_PAYLOAD_SIZE, ...options }) {
    let version = 16777217;
    let maxPayloadSize = 1024 * 1024;
    const resolver = new PromiseResolver();
    const authProcessor = new AdbAuthenticationProcessor(authenticators, credentialStore);
    const abortController = new AbortController();
    const pipe = connection2.readable.pipeTo(new WritableStream({
      async write(packet) {
        switch (packet.command) {
          case AdbCommand.Connect:
            version = Math.min(version, packet.arg0);
            maxPayloadSize = Math.min(maxPayloadSize, packet.arg1);
            resolver.resolve(decodeUtf8(packet.payload));
            break;
          case AdbCommand.Auth: {
            const response = await authProcessor.process(packet);
            await sendPacket(response);
            break;
          }
          default:
            break;
        }
      }
    }), {
      // Don't cancel the source ReadableStream on AbortSignal abort.
      preventCancel: true,
      signal: abortController.signal
    }).then(() => {
      resolver.reject(new Error("Connection closed unexpectedly"));
    }, (e) => {
      resolver.reject(e);
    });
    const writer = connection2.writable.getWriter();
    async function sendPacket(init) {
      init.checksum = calculateChecksum(init.payload);
      init.magic = init.command ^ 4294967295;
      await Consumable.WritableStream.write(writer, init);
    }
    const actualFeatures = features.slice();
    if (initialDelayedAckBytes <= 0) {
      const index = features.indexOf(AdbFeature.DelayedAck);
      if (index !== -1) {
        actualFeatures.splice(index, 1);
      }
    }
    let banner;
    try {
      await sendPacket({
        command: AdbCommand.Connect,
        arg0: version,
        arg1: maxPayloadSize,
        // The terminating `;` is required in formal definition
        // But ADB daemon (all versions) can still work without it
        payload: encodeUtf8(`host::features=${actualFeatures.join(",")}`)
      });
      banner = await resolver.promise;
    } finally {
      abortController.abort();
      writer.releaseLock();
      await pipe;
    }
    return new _AdbDaemonTransport({
      serial,
      connection: connection2,
      version,
      maxPayloadSize,
      banner,
      features: actualFeatures,
      initialDelayedAckBytes,
      ...options
    });
  }
  #connection;
  get connection() {
    return this.#connection;
  }
  #dispatcher;
  #serial;
  get serial() {
    return this.#serial;
  }
  #protocolVersion;
  get protocolVersion() {
    return this.#protocolVersion;
  }
  get maxPayloadSize() {
    return this.#dispatcher.options.maxPayloadSize;
  }
  #banner;
  get banner() {
    return this.#banner;
  }
  get disconnected() {
    return this.#dispatcher.disconnected;
  }
  #clientFeatures;
  get clientFeatures() {
    return this.#clientFeatures;
  }
  constructor({ serial, connection: connection2, version, banner, features = ADB_DAEMON_DEFAULT_FEATURES, initialDelayedAckBytes, ...options }) {
    this.#serial = serial;
    this.#connection = connection2;
    this.#banner = AdbBanner.parse(banner);
    this.#clientFeatures = features;
    if (features.includes(AdbFeature.DelayedAck)) {
      if (initialDelayedAckBytes <= 0) {
        throw new TypeError("`initialDelayedAckBytes` must be greater than 0 when DelayedAck feature is enabled.");
      }
      if (!this.#banner.features.includes(AdbFeature.DelayedAck)) {
        initialDelayedAckBytes = 0;
      }
    } else {
      initialDelayedAckBytes = 0;
    }
    let calculateChecksum2;
    let appendNullToServiceString;
    if (version >= ADB_DAEMON_VERSION_OMIT_CHECKSUM) {
      calculateChecksum2 = false;
      appendNullToServiceString = false;
    } else {
      calculateChecksum2 = true;
      appendNullToServiceString = true;
    }
    this.#dispatcher = new AdbPacketDispatcher(connection2, {
      calculateChecksum: calculateChecksum2,
      appendNullToServiceString,
      initialDelayedAckBytes,
      ...options
    });
    this.#protocolVersion = version;
  }
  connect(service) {
    return this.#dispatcher.createSocket(service);
  }
  addReverseTunnel(handler, address) {
    if (!address) {
      const id = Math.random().toString().substring(2);
      address = `localabstract:reverse_${id}`;
    }
    this.#dispatcher.addReverseTunnel(address, handler);
    return address;
  }
  removeReverseTunnel(address) {
    this.#dispatcher.removeReverseTunnel(address);
  }
  clearReverseTunnels() {
    this.#dispatcher.clearReverseTunnels();
  }
  close() {
    return this.#dispatcher.close();
  }
};

// node_modules/@yume-chan/adb-daemon-webusb/esm/utils.js
function isErrorName(e, name) {
  return typeof e === "object" && e !== null && "name" in e && e.name === name;
}
function isUsbInterfaceFilter(filter) {
  return filter.classCode !== void 0 && filter.subclassCode !== void 0 && filter.protocolCode !== void 0;
}
function matchUsbInterfaceFilter(alternate, filter) {
  return alternate.interfaceClass === filter.classCode && alternate.interfaceSubclass === filter.subclassCode && alternate.interfaceProtocol === filter.protocolCode;
}
function findUsbInterface(device, filter) {
  for (const configuration of device.configurations) {
    for (const interface_ of configuration.interfaces) {
      for (const alternate of interface_.alternates) {
        if (matchUsbInterfaceFilter(alternate, filter)) {
          return { configuration, interface_, alternate };
        }
      }
    }
  }
  return void 0;
}
function padNumber(value) {
  return value.toString(16).padStart(4, "0");
}
function getSerialNumber(device) {
  if (device.serialNumber) {
    return device.serialNumber;
  }
  return padNumber(device.vendorId) + "x" + padNumber(device.productId);
}
function findUsbEndpoints(endpoints) {
  if (endpoints.length === 0) {
    throw new TypeError("No endpoints given");
  }
  let inEndpoint;
  let outEndpoint;
  for (const endpoint of endpoints) {
    switch (endpoint.direction) {
      case "in":
        inEndpoint = endpoint;
        if (outEndpoint) {
          return { inEndpoint, outEndpoint };
        }
        break;
      case "out":
        outEndpoint = endpoint;
        if (inEndpoint) {
          return { inEndpoint, outEndpoint };
        }
        break;
    }
  }
  if (!inEndpoint) {
    throw new TypeError("No input endpoint found.");
  }
  if (!outEndpoint) {
    throw new TypeError("No output endpoint found.");
  }
  throw new Error("unreachable");
}
function matchFilter(device, filter) {
  if (filter.vendorId !== void 0 && device.vendorId !== filter.vendorId) {
    return false;
  }
  if (filter.productId !== void 0 && device.productId !== filter.productId) {
    return false;
  }
  if (filter.serialNumber !== void 0 && getSerialNumber(device) !== filter.serialNumber) {
    return false;
  }
  if (isUsbInterfaceFilter(filter)) {
    return findUsbInterface(device, filter) || false;
  }
  return true;
}
function matchFilters(device, filters, exclusionFilters) {
  if (exclusionFilters && exclusionFilters.length > 0) {
    if (matchFilters(device, exclusionFilters)) {
      return false;
    }
  }
  for (const filter of filters) {
    const result = matchFilter(device, filter);
    if (result) {
      return result;
    }
  }
  return false;
}

// node_modules/@yume-chan/adb-daemon-webusb/esm/device.js
var AdbDefaultInterfaceFilter = {
  classCode: 255,
  subclassCode: 66,
  protocolCode: 1
};
function mergeDefaultAdbInterfaceFilter(filters) {
  if (!filters || filters.length === 0) {
    return [AdbDefaultInterfaceFilter];
  } else {
    return filters.map((filter) => ({
      ...filter,
      classCode: filter.classCode ?? AdbDefaultInterfaceFilter.classCode,
      subclassCode: filter.subclassCode ?? AdbDefaultInterfaceFilter.subclassCode,
      protocolCode: filter.protocolCode ?? AdbDefaultInterfaceFilter.protocolCode
    }));
  }
}
var Uint8ArrayExactReadable = class {
  #data;
  #position;
  get position() {
    return this.#position;
  }
  constructor(data) {
    this.#data = data;
    this.#position = 0;
  }
  readExactly(length) {
    const result = this.#data.subarray(this.#position, this.#position + length);
    this.#position += length;
    return result;
  }
};
var AdbDaemonWebUsbConnection = class {
  #device;
  get device() {
    return this.#device;
  }
  #inEndpoint;
  get inEndpoint() {
    return this.#inEndpoint;
  }
  #outEndpoint;
  get outEndpoint() {
    return this.#outEndpoint;
  }
  #readable;
  get readable() {
    return this.#readable;
  }
  #writable;
  get writable() {
    return this.#writable;
  }
  constructor(device, inEndpoint, outEndpoint, usbManager) {
    this.#device = device;
    this.#inEndpoint = inEndpoint;
    this.#outEndpoint = outEndpoint;
    let closed2 = false;
    const duplex = new DuplexStreamFactory({
      close: async () => {
        try {
          closed2 = true;
          await device.raw.close();
        } catch {
        }
      },
      dispose: () => {
        closed2 = true;
        usbManager.removeEventListener("disconnect", handleUsbDisconnect);
      }
    });
    function handleUsbDisconnect(e) {
      if (e.device === device.raw) {
        duplex.dispose().catch(unreachable);
      }
    }
    usbManager.addEventListener("disconnect", handleUsbDisconnect);
    this.#readable = duplex.wrapReadable(new ReadableStream2({
      pull: async (controller) => {
        const packet = await this.#transferIn();
        if (packet) {
          controller.enqueue(packet);
        } else {
          controller.close();
        }
      }
    }, { highWaterMark: 0 }));
    const zeroMask = outEndpoint.packetSize - 1;
    this.#writable = pipeFrom(duplex.createWritable(new maybe_consumable_ns_exports.WritableStream({
      write: async (chunk) => {
        try {
          await device.raw.transferOut(outEndpoint.endpointNumber, chunk);
          if (zeroMask && (chunk.length & zeroMask) === 0) {
            await device.raw.transferOut(outEndpoint.endpointNumber, EmptyUint8Array);
          }
        } catch (e) {
          if (closed2) {
            return;
          }
          throw e;
        }
      }
    })), new AdbPacketSerializeStream());
  }
  async #transferIn() {
    try {
      while (true) {
        const result = await this.#device.raw.transferIn(this.#inEndpoint.endpointNumber, this.#inEndpoint.packetSize);
        if (result.data.byteLength !== 24) {
          continue;
        }
        const buffer2 = new Uint8Array(result.data.buffer);
        const stream = new Uint8ArrayExactReadable(buffer2);
        const packet = AdbPacketHeader.deserialize(stream);
        if (packet.magic !== (packet.command ^ 4294967295)) {
          continue;
        }
        if (packet.payloadLength !== 0) {
          const result2 = await this.#device.raw.transferIn(this.#inEndpoint.endpointNumber, packet.payloadLength);
          packet.payload = new Uint8Array(result2.data.buffer);
        } else {
          packet.payload = EmptyUint8Array;
        }
        return packet;
      }
    } catch (e) {
      if (isErrorName(e, "NetworkError")) {
        await new Promise((resolve) => {
          setTimeout(() => {
            resolve();
          }, 100);
        });
        if (closed) {
          return void 0;
        }
      }
      throw e;
    }
  }
};
var AdbDaemonWebUsbDevice = class _AdbDaemonWebUsbDevice {
  #interface;
  #usbManager;
  #raw;
  get raw() {
    return this.#raw;
  }
  #serial;
  get serial() {
    return this.#serial;
  }
  get name() {
    return this.#raw.productName;
  }
  /**
   * Create a new instance of `AdbDaemonWebUsbConnection` using a specified `USBDevice` instance
   *
   * @param device The `USBDevice` instance obtained elsewhere.
   * @param filters The filters to use when searching for ADB interface. Defaults to {@link ADB_DEFAULT_DEVICE_FILTER}.
   */
  constructor(device, interface_, usbManager) {
    this.#raw = device;
    this.#serial = getSerialNumber(device);
    this.#interface = interface_;
    this.#usbManager = usbManager;
  }
  async #claimInterface() {
    if (!this.#raw.opened) {
      await this.#raw.open();
    }
    const { configuration, interface_, alternate } = this.#interface;
    if (this.#raw.configuration?.configurationValue !== configuration.configurationValue) {
      await this.#raw.selectConfiguration(configuration.configurationValue);
    }
    if (!interface_.claimed) {
      try {
        await this.#raw.claimInterface(interface_.interfaceNumber);
      } catch (e) {
        if (isErrorName(e, "NetworkError")) {
          throw new _AdbDaemonWebUsbDevice.DeviceBusyError(e);
        }
        throw e;
      }
    }
    if (interface_.alternate.alternateSetting !== alternate.alternateSetting) {
      await this.#raw.selectAlternateInterface(interface_.interfaceNumber, alternate.alternateSetting);
    }
    return findUsbEndpoints(alternate.endpoints);
  }
  /**
   * Open the device and create a new connection to the ADB Daemon.
   */
  async connect() {
    const { inEndpoint, outEndpoint } = await this.#claimInterface();
    return new AdbDaemonWebUsbConnection(this, inEndpoint, outEndpoint, this.#usbManager);
  }
};
(function(AdbDaemonWebUsbDevice2) {
  class DeviceBusyError extends Error {
    constructor(cause) {
      super("The device is already in used by another program", {
        cause
      });
    }
  }
  AdbDaemonWebUsbDevice2.DeviceBusyError = DeviceBusyError;
})(AdbDaemonWebUsbDevice || (AdbDaemonWebUsbDevice = {}));

// node_modules/@yume-chan/adb-daemon-webusb/esm/observer.js
var AdbDaemonWebUsbDeviceObserver = class {
  #filters;
  #exclusionFilters;
  #usbManager;
  #onDeviceAdd = new EventEmitter();
  onDeviceAdd = this.#onDeviceAdd.event;
  #onDeviceRemove = new EventEmitter();
  onDeviceRemove = this.#onDeviceRemove.event;
  #onListChange = new EventEmitter();
  onListChange = this.#onListChange.event;
  current = [];
  constructor(usb, options = {}) {
    this.#filters = mergeDefaultAdbInterfaceFilter(options.filters);
    this.#exclusionFilters = options.exclusionFilters;
    this.#usbManager = usb;
    this.#usbManager.addEventListener("connect", this.#handleConnect);
    this.#usbManager.addEventListener("disconnect", this.#handleDisconnect);
  }
  #handleConnect = (e) => {
    const interface_ = matchFilters(e.device, this.#filters, this.#exclusionFilters);
    if (!interface_) {
      return;
    }
    const device = new AdbDaemonWebUsbDevice(e.device, interface_, this.#usbManager);
    this.#onDeviceAdd.fire([device]);
    this.current.push(device);
    this.#onListChange.fire(this.current);
  };
  #handleDisconnect = (e) => {
    const index = this.current.findIndex((device) => device.raw === e.device);
    if (index !== -1) {
      const device = this.current[index];
      this.#onDeviceRemove.fire([device]);
      this.current[index] = this.current[this.current.length - 1];
      this.current.length -= 1;
      this.#onListChange.fire(this.current);
    }
  };
  stop() {
    this.#usbManager.removeEventListener("connect", this.#handleConnect);
    this.#usbManager.removeEventListener("disconnect", this.#handleDisconnect);
    this.#onDeviceAdd.dispose();
    this.#onDeviceRemove.dispose();
    this.#onListChange.dispose();
  }
};

// node_modules/@yume-chan/adb-daemon-webusb/esm/manager.js
var AdbDaemonWebUsbDeviceManager = class _AdbDaemonWebUsbDeviceManager {
  /**
   * Gets the instance of {@link AdbDaemonWebUsbDeviceManager} using browser WebUSB implementation.
   *
   * May be `undefined` if current runtime does not support WebUSB.
   */
  static BROWSER = typeof globalThis.navigator !== "undefined" && !!globalThis.navigator.usb ? new _AdbDaemonWebUsbDeviceManager(globalThis.navigator.usb) : void 0;
  #usbManager;
  /**
   * Create a new instance of {@link AdbDaemonWebUsbDeviceManager} using the specified WebUSB implementation.
   * @param usbManager A WebUSB compatible interface.
   */
  constructor(usbManager) {
    this.#usbManager = usbManager;
  }
  /**
   * Call `USB#requestDevice()` to prompt the user to select a device.
   */
  async requestDevice(options = {}) {
    const filters = mergeDefaultAdbInterfaceFilter(options.filters);
    try {
      const device = await this.#usbManager.requestDevice({
        filters,
        exclusionFilters: options.exclusionFilters
      });
      const interface_ = matchFilters(device, filters, options.exclusionFilters);
      if (!interface_) {
        return void 0;
      }
      return new AdbDaemonWebUsbDevice(device, interface_, this.#usbManager);
    } catch (e) {
      if (isErrorName(e, "NotFoundError")) {
        return void 0;
      }
      throw e;
    }
  }
  /**
   * Get all connected and requested devices that match the specified filters.
   */
  async getDevices(options = {}) {
    const filters = mergeDefaultAdbInterfaceFilter(options.filters);
    const devices = await this.#usbManager.getDevices();
    const result = [];
    for (const device of devices) {
      const interface_ = matchFilters(device, filters, options.exclusionFilters);
      if (interface_) {
        result.push(new AdbDaemonWebUsbDevice(device, interface_, this.#usbManager));
      }
    }
    return result;
  }
  trackDevices(options = {}) {
    return new AdbDaemonWebUsbDeviceObserver(this.#usbManager, options);
  }
};

// node_modules/@yume-chan/adb-credential-web/esm/index.js
function openDatabase() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open("Tango", 1);
    request.onerror = () => {
      reject(request.error);
    };
    request.onupgradeneeded = () => {
      const db = request.result;
      db.createObjectStore("Authentication", { autoIncrement: true });
    };
    request.onsuccess = () => {
      const db = request.result;
      resolve(db);
    };
  });
}
async function saveKey(key) {
  const db = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = db.transaction("Authentication", "readwrite");
    const store = transaction.objectStore("Authentication");
    const putRequest = store.add(key);
    putRequest.onerror = () => {
      reject(putRequest.error);
    };
    putRequest.onsuccess = () => {
      resolve();
    };
    transaction.onerror = () => {
      reject(transaction.error);
    };
    transaction.oncomplete = () => {
      db.close();
    };
  });
}
async function getAllKeys() {
  const db = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = db.transaction("Authentication", "readonly");
    const store = transaction.objectStore("Authentication");
    const getRequest = store.getAll();
    getRequest.onerror = () => {
      reject(getRequest.error);
    };
    getRequest.onsuccess = () => {
      resolve(getRequest.result);
    };
    transaction.onerror = () => {
      reject(transaction.error);
    };
    transaction.oncomplete = () => {
      db.close();
    };
  });
}
var AdbWebCredentialStore = class {
  #appName;
  constructor(appName = "Tango") {
    this.#appName = appName;
  }
  /**
   * Generates a RSA private key and store it into LocalStorage.
   *
   * Calling this method multiple times will overwrite the previous key.
   *
   * @returns The private key in PKCS #8 format.
   */
  async generateKey() {
    const { privateKey: cryptoKey } = await crypto.subtle.generateKey({
      name: "RSASSA-PKCS1-v1_5",
      modulusLength: 2048,
      // 65537
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: "SHA-1"
    }, true, ["sign", "verify"]);
    const privateKey = new Uint8Array(await crypto.subtle.exportKey("pkcs8", cryptoKey));
    await saveKey(privateKey);
    return {
      buffer: privateKey,
      name: `${this.#appName}@${globalThis.location.hostname}`
    };
  }
  /**
   * Yields the stored RSA private key.
   *
   * This method returns a generator, so `for await...of...` loop should be used to read the key.
   */
  async *iterateKeys() {
    for (const key of await getAllKeys()) {
      yield {
        buffer: key,
        name: `${this.#appName}@${globalThis.location.hostname}`
      };
    }
  }
};

// assets/connection-diagnose.js
function analyzeConnectionLogs(text, lang = "ru") {
  const raw = String(text || "");
  const log2 = raw.toLowerCase();
  const rules = RULES.map((rule) => ({
    ...rule,
    hit: rule.test(raw, log2)
  })).filter((r) => r.hit);
  if (!raw.trim()) {
    return localize(
      {
        code: "empty",
        titleRu: "Logcat \u043F\u0443\u0441\u0442\u043E\u0439",
        titleEn: "Logcat is empty",
        detailRu: "\u041F\u043E ADB \u043D\u0435 \u0432\u0438\u0434\u043D\u043E \u0441\u0432\u0435\u0436\u0438\u0445 \u0441\u0442\u0440\u043E\u043A JePlay. \u041E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 JePlay, \u043F\u043E\u043F\u0440\u043E\u0431\u0443\u0439\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u044C\u0441\u044F, \u043F\u043E\u043A\u0430 \u0438\u0434\u0451\u0442 \u0441\u0431\u043E\u0440, \u0437\u0430\u0442\u0435\u043C \u0437\u0430\u0432\u0435\u0440\u0448\u0438\u0442\u0435 \u0430\u043D\u0430\u043B\u0438\u0437.",
        detailEn: "No recent JePlay lines over ADB. Open JePlay, try connecting while collection runs, then finish analysis.",
        stepsRu: [
          "\u041E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 JePlay \u043D\u0430 \u0413\u0423",
          "\u0417\u0430\u043F\u0443\u0441\u0442\u0438\u0442\u0435 \u0434\u0438\u0430\u0433\u043D\u043E\u0441\u0442\u0438\u043A\u0443 \u0438 \u0441\u0440\u0430\u0437\u0443 \u043F\u043E\u043F\u0440\u043E\u0431\u0443\u0439\u0442\u0435 wireless",
          "\u041D\u0430\u0436\u043C\u0438\u0442\u0435 \xAB\u0417\u0430\u0432\u0435\u0440\u0448\u0438\u0442\u044C \u0430\u043D\u0430\u043B\u0438\u0437\xBB"
        ],
        stepsEn: [
          "Open JePlay on the head unit",
          "Start diagnostics and immediately try wireless",
          "Press \u201CFinish analysis\u201D"
        ]
      },
      lang
    );
  }
  if (!rules.length) {
    const hasWireless = /phase=WIRELESS|wireless bring-up|HotspotReady|ConnectingBluetooth/i.test(raw);
    const looksOk = /WirelessActive|RunningWireless|wireless carplay active/i.test(raw);
    if (looksOk) {
      return localize(
        {
          code: "ok",
          titleRu: "\u041F\u043E \u043B\u043E\u0433\u0430\u043C \u0441\u0435\u0441\u0441\u0438\u044F \u0432\u044B\u0433\u043B\u044F\u0434\u0435\u043B\u0430 \u0440\u0430\u0431\u043E\u0447\u0435\u0439",
          titleEn: "Logs look like a working session",
          detailRu: "\u0412 \u043B\u043E\u0433\u0430\u0445 \u0435\u0441\u0442\u044C \u043F\u0440\u0438\u0437\u043D\u0430\u043A\u0438 \u0430\u043A\u0442\u0438\u0432\u043D\u043E\u0433\u043E wireless CarPlay. \u0415\u0441\u043B\u0438 \u0441\u0435\u0439\u0447\u0430\u0441 \u0447\u0451\u0440\u043D\u044B\u0439 \u044D\u043A\u0440\u0430\u043D \u2014 \u043F\u0435\u0440\u0435\u0437\u0430\u043F\u0443\u0441\u0442\u0438\u0442\u0435 JePlay \u0438 \u043F\u0440\u0438\u0448\u043B\u0438\u0442\u0435 \u0441\u0432\u0435\u0436\u0438\u0439 \u043E\u0442\u0447\u0451\u0442.",
          detailEn: "Logs show signs of an active wireless CarPlay session. If the screen is black now, restart JePlay and send a fresh report.",
          stepsRu: ["\u041F\u0435\u0440\u0435\u0437\u0430\u043F\u0443\u0441\u0442\u0438\u0442\u0435 JePlay", "\u0415\u0441\u043B\u0438 \u0441\u043D\u043E\u0432\u0430 \u0441\u0431\u043E\u0439 \u2014 \u043E\u0442\u043F\u0440\u0430\u0432\u044C\u0442\u0435 \u043B\u043E\u0433\u0438 \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0443"],
          stepsEn: ["Restart JePlay", "If it fails again \u2014 send the logs to the developer"]
        },
        lang
      );
    }
    return localize(
      {
        code: "unknown",
        titleRu: hasWireless ? "\u0422\u043E\u0447\u043D\u0430\u044F \u043F\u0440\u0438\u0447\u0438\u043D\u0430 \u043F\u043E \u0448\u0430\u0431\u043B\u043E\u043D\u0430\u043C \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D\u0430" : "\u0412 \u043B\u043E\u0433\u0430\u0445 \u043C\u0430\u043B\u043E \u0434\u0430\u043D\u043D\u044B\u0445 \u043E wireless",
        titleEn: hasWireless ? "No matching failure pattern" : "Little wireless data in the logs",
        detailRu: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0447\u0435\u0441\u043A\u0438\u0439 \u0440\u0430\u0437\u0431\u043E\u0440 \u043D\u0435 \u043D\u0430\u0448\u0451\u043B \u0438\u0437\u0432\u0435\u0441\u0442\u043D\u044B\u0439 \u0441\u0431\u043E\u0439. \u041E\u0442\u043F\u0440\u0430\u0432\u044C\u0442\u0435 \u043B\u043E\u0433\u0438 \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0443 \u0432\u043C\u0435\u0441\u0442\u0435 \u0441 Remote debug ID.",
        detailEn: "Automatic analysis found no known failure. Send the logs to the developer with your Remote debug ID.",
        stepsRu: [
          "\u041D\u0430\u0436\u043C\u0438\u0442\u0435 \xAB\u041E\u0442\u043F\u0440\u0430\u0432\u0438\u0442\u044C \u043B\u043E\u0433\u0438 \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0443\xBB",
          "\u041F\u0435\u0440\u0435\u0434\u0430\u0439\u0442\u0435 \u0432 \u043F\u043E\u0434\u0434\u0435\u0440\u0436\u043A\u0443 Remote debug ID \u0441\u043E \u0441\u0442\u0440\u0430\u043D\u0438\u0446\u044B \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0438"
        ],
        stepsEn: [
          "Press \u201CSend logs to developer\u201D",
          "Give support the Remote debug ID from the install page"
        ]
      },
      lang
    );
  }
  const best = rules[0];
  return localize(best, lang);
}
function localize(rule, lang) {
  const en = lang === "en";
  return {
    code: rule.code,
    title: en ? rule.titleEn : rule.titleRu,
    detail: en ? rule.detailEn : rule.detailRu,
    steps: en ? rule.stepsEn : rule.stepsRu
  };
}
var RULES = [
  {
    code: "softap_password",
    test: (raw, log2) => /JAECOO_SOFTAP_PASSWORD_REQUIRED/i.test(raw) || /settings_jaecoo_need_password|need the password for|укажите пароль SoftAP/i.test(raw) && /HOTSPOT_CONFIGURATION/i.test(raw) || /passphraseLen=0|empty passphrase|manualHotspotPassphrase/i.test(log2) && /jaecoo|softap|JAECOO_BUILTIN/i.test(raw),
    titleRu: "\u041D\u0435 \u0443\u043A\u0430\u0437\u0430\u043D \u043F\u0430\u0440\u043E\u043B\u044C SoftAP",
    titleEn: "SoftAP password is missing",
    detailRu: "JePlay \u043F\u043E\u0434\u043D\u044F\u043B \u0442\u043E\u0447\u043A\u0443 \u0434\u043E\u0441\u0442\u0443\u043F\u0430 \u043C\u0430\u0448\u0438\u043D\u044B, \u043D\u043E \u043F\u0430\u0440\u043E\u043B\u044C \u0441\u0435\u0442\u0438 \u043D\u0435 \u0441\u043E\u0445\u0440\u0430\u043D\u0451\u043D. \u0411\u0435\u0437 \u043D\u0435\u0433\u043E iPhone \u043D\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u0441\u044F \u043A Wi\u2011Fi \u0430\u0432\u0442\u043E\u043C\u043E\u0431\u0438\u043B\u044F.",
    detailEn: "JePlay brought up the car SoftAP, but the Wi\u2011Fi password is not saved. Without it the iPhone cannot join the car hotspot.",
    stepsRu: [
      "\u0412 JePlay \u2192 \u041F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u0435 \u2192 \u0432\u0441\u0442\u0440\u043E\u0435\u043D\u043D\u044B\u0439 SoftAP \u0441\u043E\u0445\u0440\u0430\u043D\u0438\u0442\u0435 \u043F\u0430\u0440\u043E\u043B\u044C (iPhone: Wi\u2011Fi \u2192 \u24D8 \u0443 \u0441\u0435\u0442\u0438 HS\u2026 \u2192 \u041F\u0430\u0440\u043E\u043B\u044C)",
      "\u0418\u043B\u0438 \u043D\u0430 \u0441\u0442\u0440\u0430\u043D\u0438\u0446\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0438: \u0423\u0442\u0438\u043B\u0438\u0442\u044B \u2192 \xAB\u041F\u0435\u0440\u0435\u0447\u0438\u0442\u0430\u0442\u044C \u043F\u0430\u0440\u043E\u043B\u044C Hotspot\xBB",
      "\u041F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u0435"
    ],
    stepsEn: [
      "In JePlay \u2192 Connection \u2192 built-in SoftAP, save the password (iPhone: Wi\u2011Fi \u2192 \u24D8 on HS\u2026 \u2192 Password)",
      "Or on the install page: Utilities \u2192 \u201CRe-read Hotspot password\u201D",
      "Try connecting again"
    ]
  },
  {
    code: "iphone_unpaired",
    test: (raw) => /no longer paired|Choose it again in DiPlay|выбранный iPhone больше не сопряжён/i.test(raw),
    titleRu: "iPhone \u043D\u0435 \u0441\u043E\u043F\u0440\u044F\u0436\u0451\u043D \u043F\u043E Bluetooth",
    titleEn: "iPhone is not Bluetooth-paired",
    detailRu: "JePlay \u043D\u0435 \u0432\u0438\u0434\u0438\u0442 \u0432\u044B\u0431\u0440\u0430\u043D\u043D\u044B\u0439 iPhone \u0432 \u0441\u043F\u0438\u0441\u043A\u0435 \u0441\u043E\u043F\u0440\u044F\u0436\u0451\u043D\u043D\u044B\u0445 \u0443\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432 Bluetooth \u0433\u043E\u043B\u043E\u0432\u043D\u043E\u0433\u043E \u0443\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u0430.",
    detailEn: "JePlay cannot see the selected iPhone among the head unit\u2019s paired Bluetooth devices.",
    stepsRu: [
      "\u041D\u0430 \u0413\u0423: Bluetooth \u2192 \u0437\u0430\u0431\u044B\u0442\u044C iPhone",
      "\u041D\u0430 iPhone: \u0437\u0430\u0431\u044B\u0442\u044C \u044D\u0442\u0443 \u043C\u0430\u0448\u0438\u043D\u0443 (\u0438 \u0437\u0430\u043F\u0438\u0441\u044C CarPlay, \u0435\u0441\u043B\u0438 \u0435\u0441\u0442\u044C)",
      "\u0421\u043F\u0430\u0440\u044C\u0442\u0435 \u0437\u0430\u043D\u043E\u0432\u043E, \u0432 JePlay \u0441\u043D\u043E\u0432\u0430 \u0432\u044B\u0431\u0435\u0440\u0438\u0442\u0435 \u044D\u0442\u043E\u0442 \u0442\u0435\u043B\u0435\u0444\u043E\u043D"
    ],
    stepsEn: [
      "On the head unit: Bluetooth \u2192 forget the iPhone",
      "On the iPhone: forget this car (and any CarPlay entry)",
      "Pair again, then re-select the phone in JePlay"
    ]
  },
  {
    code: "bt_iap2_rfcomm",
    test: (raw, log2) => /Bluetooth connect failed|BluetoothSocket\.readAll|read failed, socket might closed/i.test(raw) && /iAP2|RFCOMM|ConnectingBluetooth|waitingFor=Bluetooth_iAP2/i.test(raw) || /waitingFor=Bluetooth_iAP2_authentication/i.test(raw) && /authenticated=false/i.test(log2) && /wifiConfigs=0/i.test(log2) && /tcpAccepted=0/i.test(log2),
    titleRu: "\u0421\u0431\u043E\u0439 Bluetooth iAP2 (RFCOMM)",
    titleEn: "Bluetooth iAP2 (RFCOMM) failure",
    detailRu: "\u0422\u043E\u0447\u043A\u0430 SoftAP \u0443\u0436\u0435 \u0433\u043E\u0442\u043E\u0432\u0430, \u043D\u043E JePlay \u043D\u0435 \u043C\u043E\u0436\u0435\u0442 \u043E\u0442\u043A\u0440\u044B\u0442\u044C \u0441\u043B\u0443\u0436\u0435\u0431\u043D\u044B\u0439 \u043A\u0430\u043D\u0430\u043B CarPlay \u043F\u043E Bluetooth. \u0414\u043E \u043F\u0435\u0440\u0435\u0434\u0430\u0447\u0438 Wi\u2011Fi-\u043F\u0430\u0440\u043E\u043B\u044F \u043D\u0430 iPhone \u0434\u0435\u043B\u043E \u043D\u0435 \u0434\u043E\u0445\u043E\u0434\u0438\u0442. \u0427\u0430\u0441\u0442\u043E \u043C\u0435\u0448\u0430\u0435\u0442 \u0448\u0442\u0430\u0442\u043D\u044B\u0439 CarPlay \u0438\u043B\u0438 \xAB\u0437\u0430\u043B\u0438\u043F\u0448\u0430\u044F\xBB BT-\u043F\u0430\u0440\u0430.",
    detailEn: "SoftAP is ready, but JePlay cannot open the CarPlay Bluetooth control channel. Wi\u2011Fi credentials never reach the iPhone. Built-in CarPlay or a stuck BT pairing often causes this.",
    stepsRu: [
      "\u0423\u0442\u0438\u043B\u0438\u0442\u044B \u2192 \u0432\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u0435 \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay (\u0438 TurboDog, \u0435\u0441\u043B\u0438 \u0435\u0441\u0442\u044C)",
      "\u0417\u0430\u0431\u0443\u0434\u044C\u0442\u0435 iPhone \u043D\u0430 \u0413\u0423 \u0438 \u043D\u0430 \u0442\u0435\u043B\u0435\u0444\u043E\u043D\u0435, \u0441\u043F\u0430\u0440\u044C\u0442\u0435 \u0437\u0430\u043D\u043E\u0432\u043E",
      "\u041F\u0440\u0438 \u0437\u0430\u043F\u0440\u043E\u0441\u0435 CarPlay \u043D\u0430 \u0413\u0423 \u043E\u0442\u043A\u0430\u0436\u0438\u0442\u0435\u0441\u044C; \u0432 JePlay \u0432\u044B\u0431\u0435\u0440\u0438\u0442\u0435 iPhone \u0438 \u043F\u0440\u0438\u043C\u0438\u0442\u0435 CarPlay \u043D\u0430 \u0442\u0435\u043B\u0435\u0444\u043E\u043D\u0435",
      "\u0415\u0441\u043B\u0438 \u043F\u043E\u0440\u0442 7000 \u0437\u0430\u043D\u044F\u0442 \u0448\u0442\u0430\u0442\u043D\u044B\u043C \u0441\u0442\u0435\u043A\u043E\u043C \u2014 \u043F\u0435\u0440\u0435\u0437\u0430\u0433\u0440\u0443\u0437\u0438\u0442\u0435 \u0413\u0423 \u043F\u043E\u0441\u043B\u0435 \u043E\u0442\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u044F OEM CarPlay"
    ],
    stepsEn: [
      "Utilities \u2192 disable system CarPlay (and TurboDog if present)",
      "Forget the iPhone on the head unit and phone, then pair again",
      "Decline CarPlay on the head unit prompt; in JePlay select the iPhone and accept CarPlay on the phone",
      "If port 7000 is held by the OEM stack \u2014 reboot the head unit after disabling OEM CarPlay"
    ]
  },
  {
    code: "port_7000_busy",
    test: (raw) => /preferred 7000 in use|port=7001 \(preferred 7000/i.test(raw),
    titleRu: "\u041F\u043E\u0440\u0442 AirPlay 7000 \u0437\u0430\u043D\u044F\u0442",
    titleEn: "AirPlay port 7000 is busy",
    detailRu: "JePlay \u0441\u043B\u0443\u0448\u0430\u0435\u0442 AirPlay \u043D\u0430 7001, \u043F\u043E\u0442\u043E\u043C\u0443 \u0447\u0442\u043E 7000 \u0443\u0436\u0435 \u0437\u0430\u043D\u044F\u0442 (\u0447\u0430\u0441\u0442\u043E \u0448\u0442\u0430\u0442\u043D\u044B\u043C CarPlay). \u042D\u0442\u043E \u043C\u043E\u0436\u0435\u0442 \u043C\u0435\u0448\u0430\u0442\u044C \u043E\u0431\u043D\u0430\u0440\u0443\u0436\u0435\u043D\u0438\u044E \u0441\u0435\u0440\u0432\u0438\u0441\u0430 iPhone.",
    detailEn: "JePlay is listening on AirPlay port 7001 because 7000 is already taken (often by OEM CarPlay). That can break iPhone discovery.",
    stepsRu: [
      "\u0423\u0442\u0438\u043B\u0438\u0442\u044B \u2192 \u0432\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u0435 \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay",
      "\u041F\u0435\u0440\u0435\u0437\u0430\u043F\u0443\u0441\u0442\u0438\u0442\u0435 JePlay (\u043B\u0443\u0447\u0448\u0435 \u043F\u0435\u0440\u0435\u0437\u0430\u0433\u0440\u0443\u0437\u0438\u0442\u044C \u0413\u0423)",
      "\u041F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u0435"
    ],
    stepsEn: [
      "Utilities \u2192 disable system CarPlay",
      "Restart JePlay (rebooting the head unit is better)",
      "Try connecting again"
    ]
  },
  {
    code: "first_tcp_timeout",
    test: (raw) => /FIRST_TCP_TIMEOUT|firstTcpAfterStartMs=|first tcp timeout/i.test(raw) || /authenticated=true/i.test(raw) && /tcpAccepted=0/i.test(raw) && /wifiConfigs=[1-9]/i.test(raw) && /Failed|timeout/i.test(raw),
    titleRu: "iPhone \u043D\u0435 \u043F\u0440\u0438\u0448\u0451\u043B \u043F\u043E Wi\u2011Fi (TCP/AirPlay)",
    titleEn: "iPhone never arrived over Wi\u2011Fi (TCP/AirPlay)",
    detailRu: "Bluetooth-\u0430\u0443\u0442\u0435\u043D\u0442\u0438\u0444\u0438\u043A\u0430\u0446\u0438\u044F \u0438\u043B\u0438 \u0432\u044B\u0434\u0430\u0447\u0430 Wi\u2011Fi-\u043F\u0440\u043E\u0444\u0438\u043B\u044F \u043F\u0440\u043E\u0448\u043B\u0438, \u043D\u043E TCP/AirPlay-\u0441\u0435\u0441\u0441\u0438\u044F \u0442\u0430\u043A \u0438 \u043D\u0435 \u043E\u0442\u043A\u0440\u044B\u043B\u0430\u0441\u044C. \u041E\u0431\u044B\u0447\u043D\u043E iPhone \u043D\u0435 \u0432 \u0442\u043E\u0439 \u0441\u0435\u0442\u0438 SoftAP \u0438\u043B\u0438 Auto-Join \u0432\u044B\u043A\u043B\u044E\u0447\u0435\u043D.",
    detailEn: "Bluetooth auth or Wi\u2011Fi profile delivery happened, but no TCP/AirPlay session opened. Usually the iPhone is not on the SoftAP network or Auto-Join is off.",
    stepsRu: [
      "\u041D\u0430 iPhone \u0432\u0440\u0443\u0447\u043D\u0443\u044E \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u0435\u0441\u044C \u043A \u0441\u0435\u0442\u0438 SoftAP \u043C\u0430\u0448\u0438\u043D\u044B (HS\u2026) \u0438 \u0432\u043A\u043B\u044E\u0447\u0438\u0442\u0435 \xAB\u0410\u0432\u0442\u043E\u0441\u0442\u044B\u043A\u043E\u0432\u043A\u0430\xBB",
      "\u041F\u0440\u043E\u0432\u0435\u0440\u044C\u0442\u0435 \u043F\u0430\u0440\u043E\u043B\u044C SoftAP \u0432 JePlay",
      "\u041E\u0442\u043A\u043B\u044E\u0447\u0438\u0442\u0435 VPN / \u0447\u0430\u0441\u0442\u043D\u044B\u0439 \u0430\u0434\u0440\u0435\u0441 Wi\u2011Fi \u043D\u0430 \u0432\u0440\u0435\u043C\u044F \u043F\u0440\u043E\u0432\u0435\u0440\u043A\u0438"
    ],
    stepsEn: [
      "On the iPhone, join the car SoftAP (HS\u2026) manually and enable Auto-Join",
      "Verify the SoftAP password in JePlay",
      "Turn off VPN / Private Wi\u2011Fi Address while testing"
    ]
  },
  {
    code: "hotspot_not_ready",
    test: (raw) => /HOTSPOT_NOT_READY|hotspot_network_not_ready|Hotspot network is not ready|StartingHotspot.*Failed/i.test(
      raw
    ),
    titleRu: "SoftAP / hotspot \u043D\u0435 \u0433\u043E\u0442\u043E\u0432",
    titleEn: "SoftAP / hotspot is not ready",
    detailRu: "JePlay \u043D\u0435 \u0441\u043C\u043E\u0433 \u043F\u043E\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u044C \u0433\u043E\u0442\u043E\u0432\u0443\u044E \u0442\u043E\u0447\u043A\u0443 \u0434\u043E\u0441\u0442\u0443\u043F\u0430 \u043D\u0430 \u0438\u043D\u0442\u0435\u0440\u0444\u0435\u0439\u0441\u0435 \u043C\u0430\u0448\u0438\u043D\u044B.",
    detailEn: "JePlay could not confirm a ready hotspot interface on the head unit.",
    stepsRu: [
      "\u0423\u0431\u0435\u0434\u0438\u0442\u0435\u0441\u044C, \u0447\u0442\u043E \u0432\u044B\u0431\u0440\u0430\u043D \u0440\u0435\u0436\u0438\u043C \xAB\u0432\u0441\u0442\u0440\u043E\u0435\u043D\u043D\u044B\u0439 SoftAP Jaecoo\xBB",
      "\u0412\u043A\u043B\u044E\u0447\u0438\u0442\u0435 Wi\u2011Fi / SoftAP \u043D\u0430 \u0413\u0423, \u043F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435",
      "\u0423\u0442\u0438\u043B\u0438\u0442\u044B \u2192 \u043F\u0435\u0440\u0435\u0447\u0438\u0442\u0430\u0439\u0442\u0435 \u043F\u0430\u0440\u043E\u043B\u044C Hotspot"
    ],
    stepsEn: [
      "Make sure \u201Cbuilt-in Jaecoo SoftAP\u201D mode is selected",
      "Enable Wi\u2011Fi / SoftAP on the head unit, then retry",
      "Utilities \u2192 re-read Hotspot password"
    ]
  },
  {
    code: "oem_carplay_present",
    test: (raw) => /com\.desaysv\.vehicle\.carplayapp/i.test(raw) && /enabled|Running|conflict|7000 in use/i.test(raw),
    titleRu: "\u0412\u043E\u0437\u043C\u043E\u0436\u0435\u043D \u043A\u043E\u043D\u0444\u043B\u0438\u043A\u0442 \u0441\u043E \u0448\u0442\u0430\u0442\u043D\u044B\u043C CarPlay",
    titleEn: "Possible conflict with OEM CarPlay",
    detailRu: "\u0412 \u043B\u043E\u0433\u0430\u0445 \u0444\u0438\u0433\u0443\u0440\u0438\u0440\u0443\u0435\u0442 \u0448\u0442\u0430\u0442\u043D\u044B\u0439 CarPlay Desay \u2014 \u043E\u043D \u043C\u043E\u0436\u0435\u0442 \u043F\u0435\u0440\u0435\u0445\u0432\u0430\u0442\u044B\u0432\u0430\u0442\u044C Bluetooth/AirPlay.",
    detailEn: "Logs mention Desay OEM CarPlay \u2014 it may capture Bluetooth/AirPlay.",
    stepsRu: ["\u0423\u0442\u0438\u043B\u0438\u0442\u044B \u2192 \u0432\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u0435 \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay", "\u041F\u0435\u0440\u0435\u0437\u0430\u043F\u0443\u0441\u0442\u0438\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u0435 JePlay"],
    stepsEn: ["Utilities \u2192 disable system CarPlay", "Restart the JePlay connection"]
  }
];

// assets/install.js
var PACKAGE_ID = "ru.jeplay.app";
var VERSION_URL = new URL("../version.txt", import.meta.url).href;
var DOWNLOAD_BASE = new URL("../download/", import.meta.url).href;
var HELPER_URL = new URL("./localinstall.apk", import.meta.url).href;
var REMOTE_TARGET = "/data/local/tmp/jeplay-install-target.apk";
var REMOTE_HELPER = "/data/local/tmp/jeplay-localinstall.apk";
var SOFTAP_IMPORT_PATH = "/data/local/tmp/ru.jeplay.app-softap-import";
var APCONFIG_READ_HEADER = "DIPLAY_HOTSPOT_APCONFIG_READ_V1|";
var HOTSPOT_HELPER_CLASS = "com.shilapi.xcertplay.network.CarHotspotStartMain";
var CREDENTIAL_STORE_NAME = "jeplay-webadb";
var WIFI_PACKAGE_ID = "com.obukhow.jaecoo.wifimanager";
var WIFI_VERSION_URL = new URL("../download/wifi-version.txt", import.meta.url).href;
var AUTO_PACKAGE_ID = "com.obukhow.jaecoo.automatizator";
var AUTO_VERSION_URL = new URL("../download/auto-version.txt", import.meta.url).href;
var OEM_CARPLAY_PKG = "com.desaysv.vehicle.carplayapp";
var DRIVELABS_NAVI_PKG = "ru.yandex.yandexnavi.auto";
var YANDEX_MAPS_PKGS = ["ru.yandex.yandexmaps", "ru.yandex.yandexmaps.app"];
var TURBODOG_PKG = "com.astrob.turbodog";
var V2_K = 566789n;
var RUNTIME_GRANTS = [
  "android.permission.ACCESS_FINE_LOCATION",
  "android.permission.ACCESS_COARSE_LOCATION",
  "android.permission.RECORD_AUDIO",
  "android.permission.BLUETOOTH_CONNECT",
  "android.permission.BLUETOOTH_SCAN",
  "android.permission.NEARBY_WIFI_DEVICES",
  "android.permission.POST_NOTIFICATIONS",
  "android.permission.BLUETOOTH",
  "android.permission.BLUETOOTH_ADMIN"
];
var APPOPS = [
  "SYSTEM_ALERT_WINDOW",
  "GET_USAGE_STATS",
  "WRITE_SETTINGS",
  "ACTIVATE_VPN",
  "REQUEST_INSTALL_PACKAGES",
  "MANAGE_EXTERNAL_STORAGE",
  "LEGACY_STORAGE",
  "SCHEDULE_EXACT_ALARM",
  "ACCESS_NOTIFICATIONS"
];
var WIFI_RUNTIME_GRANTS = [
  "android.permission.ACCESS_FINE_LOCATION",
  "android.permission.ACCESS_COARSE_LOCATION",
  "android.permission.WRITE_SECURE_SETTINGS",
  "android.permission.WRITE_SETTINGS"
];
var WIFI_APPOPS = ["WRITE_SETTINGS"];
var $ = (id) => document.getElementById(id);
function trackGoal(target, params) {
  if (typeof window.jeplayYmGoal === "function") {
    window.jeplayYmGoal(target, params);
  }
}
var LANG = (document.documentElement.lang || "ru").toLowerCase().startsWith("en") ? "en" : "ru";
var STRINGS = {
  ru: {
    waitingConnect: "\u041E\u0436\u0438\u0434\u0430\u043D\u0438\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u044F\u2026",
    updateOver: "\u041E\u0431\u043D\u043E\u0432\u0438\u0442\u044C \u043F\u043E\u0432\u0435\u0440\u0445",
    install: "\u0423\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u0442\u044C",
    installed: "\u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    checkingInstalled: "\u041F\u0440\u043E\u0432\u0435\u0440\u044F\u044E, \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D \u043B\u0438 JePlay\u2026",
    notInstalled: "JePlay \u043D\u0430 \u0413\u0423 \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D \u2014 \u043C\u043E\u0436\u043D\u043E \u0441\u0442\u0430\u0432\u0438\u0442\u044C \u0441 \u043D\u0443\u043B\u044F.",
    alreadyInstalled: "JePlay \u0443\u0436\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D: {label}",
    uninstalling: "\u0423\u0434\u0430\u043B\u044F\u044E {id}\u2026",
    emptyUninstallUser0: "(\u043F\u0443\u0441\u0442\u043E\u0439 \u043E\u0442\u0432\u0435\u0442 pm uninstall --user 0)",
    emptyUninstall: "(\u043F\u0443\u0441\u0442\u043E\u0439 \u043E\u0442\u0432\u0435\u0442 pm uninstall)",
    uninstallFailed: "\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u0443\u0434\u0430\u043B\u0438\u0442\u044C JePlay \u043F\u043E ADB. \u0423\u0434\u0430\u043B\u0438\u0442\u0435 \u0432\u0440\u0443\u0447\u043D\u0443\u044E: \u041D\u0430\u0441\u0442\u0440\u043E\u0439\u043A\u0438 \u2192 \u041F\u0440\u0438\u043B\u043E\u0436\u0435\u043D\u0438\u044F \u2192 JePlay \u2192 \u0423\u0434\u0430\u043B\u0438\u0442\u044C, \u0437\u0430\u0442\u0435\u043C \u043F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0443.",
    stillInstalled: "\u041F\u043E\u0441\u043B\u0435 uninstall \u043F\u0430\u043A\u0435\u0442 \u0432\u0441\u0451 \u0435\u0449\u0451 \u043D\u0430 \u043C\u0435\u0441\u0442\u0435",
    uninstalled: "JePlay \u0443\u0434\u0430\u043B\u0451\u043D",
    enterData: "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 \u0434\u0430\u043D\u043D\u044B\u0435 \u0432\u044B\u0448\u0435",
    copy: "\u041A\u043E\u043F\u0438\u0440\u043E\u0432\u0430\u0442\u044C",
    copied: "\u0421\u043A\u043E\u043F\u0438\u0440\u043E\u0432\u0430\u043D\u043E",
    selectManually: "\u0412\u044B\u0434\u0435\u043B\u0438\u0442\u0435 \u0432\u0440\u0443\u0447\u043D\u0443\u044E",
    webusbUnavailable: "WebUSB \u043D\u0435\u0434\u043E\u0441\u0442\u0443\u043F\u0435\u043D. \u041E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 \u044D\u0442\u0443 \u0441\u0442\u0440\u0430\u043D\u0438\u0446\u0443 \u0432 Chrome \u043F\u043E https:// \u0438\u043B\u0438 http://localhost",
    needSecureContext: "\u041D\u0443\u0436\u0435\u043D secure context: https:// \u0438\u043B\u0438 http://localhost (\u043D\u0435 file://)",
    pickDevice: "\u0412\u044B\u0431\u0435\u0440\u0438\u0442\u0435 \u0443\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u043E\u2026",
    openingPicker: "\u041E\u0442\u043A\u0440\u044B\u0432\u0430\u044E \u043E\u043A\u043D\u043E \u0432\u044B\u0431\u043E\u0440\u0430 USB-\u0443\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u0430 Chrome\u2026",
    deviceNotSelected: "\u0423\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u043E \u043D\u0435 \u0432\u044B\u0431\u0440\u0430\u043D\u043E",
    connecting: "\u041F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u0435\u2026",
    deviceLabel: "\u0423\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u043E: {serial}",
    noSerial: "(\u0431\u0435\u0437 serial)",
    confirmRsa: "\u0415\u0441\u043B\u0438 \u0413\u0423 \u0441\u043F\u0440\u043E\u0441\u0438\u0442 RSA \u2014 \u043F\u043E\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u0435 \u0434\u043E\u0441\u0442\u0443\u043F",
    connected: "\u041F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u043E: {serial}",
    adbReady: "ADB \u0433\u043E\u0442\u043E\u0432.",
    chooseReinstallOrUpdate: "\u0412\u044B\u0431\u0435\u0440\u0438\u0442\u0435: \u0443\u0434\u0430\u043B\u0438\u0442\u044C \u0438 \u043F\u043E\u0441\u0442\u0430\u0432\u0438\u0442\u044C \u0437\u0430\u043D\u043E\u0432\u043E, \u0438\u043B\u0438 \u043E\u0431\u043D\u043E\u0432\u0438\u0442\u044C \u043F\u043E\u0432\u0435\u0440\u0445.",
    pressInstall: "\u041D\u0430\u0436\u043C\u0438\u0442\u0435 \xAB\u0423\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u0442\u044C\xBB.",
    disconnected: "\u041E\u0442\u043A\u043B\u044E\u0447\u0435\u043D\u043E",
    readingVersion: "\u0427\u0438\u0442\u0430\u044E {url}\u2026",
    badVersion: "\u0412 version.txt \u043D\u0435\u0442 \u0440\u0430\u0441\u043F\u043E\u0437\u043D\u0430\u0432\u0430\u0435\u043C\u043E\u0439 \u0432\u0435\u0440\u0441\u0438\u0438",
    siteVersion: "\u0412\u0435\u0440\u0441\u0438\u044F \u043D\u0430 \u0441\u0430\u0439\u0442\u0435: {version}",
    downloading: "\u0421\u043A\u0430\u0447\u0438\u0432\u0430\u044E {url}\u2026",
    downloadRetry: "\u0421\u043A\u0430\u0447\u0438\u0432\u0430\u043D\u0438\u0435 \u043D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C ({message}) \u2014 \u043F\u043E\u0432\u0442\u043E\u0440 {attempt}/{total}\u2026",
    downloadFailedNetwork: "\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u0441\u043A\u0430\u0447\u0430\u0442\u044C \u0444\u0430\u0439\u043B \u0441 \u0441\u0430\u0439\u0442\u0430 (\u0441\u0435\u0442\u044C / \u0442\u0430\u0439\u043C\u0430\u0443\u0442). \u041F\u0440\u043E\u0432\u0435\u0440\u044C\u0442\u0435 \u0438\u043D\u0442\u0435\u0440\u043D\u0435\u0442 \u0438 \u043E\u0431\u043D\u043E\u0432\u0438\u0442\u0435 \u0441\u0442\u0440\u0430\u043D\u0438\u0446\u0443.",
    apkTooSmall: "\u0421\u043A\u0430\u0447\u0430\u043D\u043D\u044B\u0439 APK \u0441\u043B\u0438\u0448\u043A\u043E\u043C \u043C\u0430\u043B\u0435\u043D\u044C\u043A\u0438\u0439 \u2014 \u043F\u0440\u043E\u0432\u0435\u0440\u044C\u0442\u0435 \u0444\u0430\u0439\u043B \u043D\u0430 \u0441\u0435\u0440\u0432\u0435\u0440\u0435",
    apkSize: "APK {name}: {mb} \u041C\u0411",
    uploading: "\u0417\u0430\u0433\u0440\u0443\u0437\u043A\u0430 \u2192 {path} ({kb} \u041A\u0411)",
    helperMissing: "\u041D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D helper localinstall.apk \u043D\u0430 \u0441\u0430\u0439\u0442\u0435 (HTTP {status})",
    tryingPmInstall: "\u041F\u0440\u043E\u0431\u0443\u044E pm install\u2026",
    emptyPmInstall: "(\u043F\u0443\u0441\u0442\u043E\u0439 \u043E\u0442\u0432\u0435\u0442 pm install)",
    shellSocketFallback: "ADB \u043E\u0442\u043A\u043B\u043E\u043D\u0438\u043B \u043A\u043E\u043C\u0430\u043D\u0434\u0443 (Socket open failed) \u2014 \u0437\u0430\u043F\u0443\u0441\u043A\u0430\u044E \u0447\u0435\u0440\u0435\u0437 \u0432\u0440\u0435\u043C\u0435\u043D\u043D\u044B\u0439 sh-\u0441\u043A\u0440\u0438\u043F\u0442\u2026",
    firmwareBlocks: "\u041F\u0440\u043E\u0448\u0438\u0432\u043A\u0430 \u0431\u043B\u043E\u043A\u0438\u0440\u0443\u0435\u0442 pm install \u2014 \u0441\u0442\u0430\u0432\u043B\u044E \u0447\u0435\u0440\u0435\u0437 PackageInstaller.Session\u2026",
    pmFailedTrySession: "pm install \u043D\u0435 \u0441\u0440\u0430\u0431\u043E\u0442\u0430\u043B \u2014 \u043F\u0440\u043E\u0431\u0443\u044E PackageInstaller.Session\u2026",
    emptyLocalInstall: "(\u043F\u0443\u0441\u0442\u043E\u0439 \u043E\u0442\u0432\u0435\u0442 LocalInstall)",
    confirmOnCar: "\u041D\u0430 \u044D\u043A\u0440\u0430\u043D\u0435 \u0430\u0432\u0442\u043E\u043C\u043E\u0431\u0438\u043B\u044F \u043D\u0443\u0436\u043D\u043E \u043F\u043E\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u044C \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0443 (\u0434\u0438\u0430\u043B\u043E\u0433 Install). \u041F\u043E\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u0435 \u0438 \u043F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435.",
    installFailed: "\u0423\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0430 \u043D\u0435 \u0443\u0434\u0430\u043B\u0430\u0441\u044C (Restriction / PackageInstaller).",
    grantUnknownApps: "\u0420\u0430\u0437\u0440\u0435\u0448\u0430\u044E \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0443 \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0439 \u0438\u0437 JePlay (unknown apps)\u2026",
    notConfirmed: "\u043D\u0435 \u043F\u043E\u0434\u0442\u0432\u0435\u0440\u0436\u0434\u0435\u043D\u043E",
    unknownAppsHint: "  \u041E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0435 \u043A\u043D\u043E\u043F\u043A\u043E\u0439 \u0432 JePlay \u043C\u043E\u0436\u0435\u0442 \u0441\u043D\u043E\u0432\u0430 \u0441\u043F\u0440\u043E\u0441\u0438\u0442\u044C Settings \u2014 \u043E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 APK \u0438\u0437 Downloads.",
    grantingRuntime: "\u0412\u044B\u0434\u0430\u044E runtime-\u0440\u0430\u0437\u0440\u0435\u0448\u0435\u043D\u0438\u044F\u2026",
    grantingAppops: "\u0412\u044B\u0434\u0430\u044E appops\u2026",
    openNetwork: "(\u043E\u0442\u043A\u0440\u044B\u0442\u0430\u044F \u0441\u0435\u0442\u044C)",
    readingSoftAp: "\u0427\u0438\u0442\u0430\u044E SoftAP (SSID/\u043F\u0430\u0440\u043E\u043B\u044C) \u0447\u0435\u0440\u0435\u0437 ADB\u2026",
    softApUnread: "SoftAP \u043D\u0435 \u043F\u0440\u043E\u0447\u0438\u0442\u0430\u043D ({error}). \u041F\u0430\u0440\u043E\u043B\u044C \u043C\u043E\u0436\u043D\u043E \u0432\u0432\u0435\u0441\u0442\u0438 \u0432 JePlay \u0441 iPhone.",
    noResponse: "\u043D\u0435\u0442 \u043E\u0442\u0432\u0435\u0442\u0430",
    softApWritten: "\u0417\u0430\u043F\u0438\u0441\u0430\u043B \u043D\u0430\u0441\u0442\u0440\u043E\u0439\u043A\u0438 SoftAP \u2192 {path} (JePlay \u043F\u043E\u0434\u0445\u0432\u0430\u0442\u0438\u0442 \u043F\u0440\u0438 \u0437\u0430\u043F\u0443\u0441\u043A\u0435)",
    connectFirst: "\u0421\u043D\u0430\u0447\u0430\u043B\u0430 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u0435 \u0443\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u043E",
    reinstalling: "\u041F\u0435\u0440\u0435\u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0430\u2026",
    installing: "\u0423\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0430\u2026",
    nothingToUninstall: "\u0423\u0434\u0430\u043B\u044F\u0442\u044C \u043D\u0435\u0447\u0435\u0433\u043E \u2014 JePlay \u0443\u0436\u0435 \u043E\u0442\u0441\u0443\u0442\u0441\u0442\u0432\u0443\u0435\u0442.",
    packageMissing: "(\u043F\u0430\u043A\u0435\u0442 \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D \u043F\u043E\u0441\u043B\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0438)",
    packageNotFound: "\u041F\u0430\u043A\u0435\u0442 ru.jeplay.app \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D \u043F\u043E\u0441\u043B\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0438",
    done: "\u0413\u043E\u0442\u043E\u0432\u043E",
    softApOk: " SoftAP \xAB{ssid}\xBB \u0437\u0430\u043F\u0438\u0441\u0430\u043D \u0432 JePlay \u2014 \u043E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 \u043F\u0440\u0438\u043B\u043E\u0436\u0435\u043D\u0438\u0435 \u043D\u0430 \u0413\u0423.",
    softApFail: " SoftAP \u0441 \u0413\u0423 \u043D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u043F\u0440\u043E\u0447\u0438\u0442\u0430\u0442\u044C \u2014 \u043F\u0430\u0440\u043E\u043B\u044C \u0432\u0432\u0435\u0434\u0438\u0442\u0435 \u0432 JePlay \u0441 iPhone.",
    reinstalled: "\u043F\u0435\u0440\u0435\u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    installedWord: "\u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    success: "\u0423\u0441\u043F\u0435\u0445: JePlay {version}",
    installError: "\u041E\u0448\u0438\u0431\u043A\u0430 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0438: {message}",
    openHttps: "\u041E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 \u0447\u0435\u0440\u0435\u0437 http://localhost \u0438\u043B\u0438 https://",
    fileProtocol: "WebUSB \u043D\u0435 \u0440\u0430\u0431\u043E\u0442\u0430\u0435\u0442 \u0441 file:// \u2014 \u043F\u043E\u0434\u043D\u0438\u043C\u0438\u0442\u0435 \u043B\u043E\u043A\u0430\u043B\u044C\u043D\u044B\u0439 \u0441\u0435\u0440\u0432\u0435\u0440 \u0438\u043B\u0438 \u043E\u0442\u043A\u0440\u043E\u0439\u0442\u0435 \u0441\u0430\u0439\u0442 \u043F\u043E HTTPS.",
    debugSession: "Remote debug ID: {id}",
    debugCmd: "Remote debug \u2192 {cmd}",
    debugFailed: "Remote debug \u043D\u0435\u0434\u043E\u0441\u0442\u0443\u043F\u0435\u043D: {error}",
    utilities: "\u0423\u0442\u0438\u043B\u0438\u0442\u044B",
    utilDisableCarplay: "\u0412\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u044C \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay",
    utilEnableCarplay: "\u0412\u043A\u043B\u044E\u0447\u0438\u0442\u044C \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay",
    utilDisableDrivelabs: "\u0412\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u044C \u043D\u0430\u0432\u0438\u0433\u0430\u0442\u043E\u0440 DriveLabs",
    utilEnableDrivelabs: "\u0412\u043A\u043B\u044E\u0447\u0438\u0442\u044C \u043D\u0430\u0432\u0438\u0433\u0430\u0442\u043E\u0440 DriveLabs",
    utilDisableMaps: "\u0412\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u044C \u042F\u043D\u0434\u0435\u043A\u0441.\u041A\u0430\u0440\u0442\u044B",
    utilEnableMaps: "\u0412\u043A\u043B\u044E\u0447\u0438\u0442\u044C \u042F\u043D\u0434\u0435\u043A\u0441.\u041A\u0430\u0440\u0442\u044B",
    utilDisableTurbodog: "\u0412\u044B\u043A\u043B\u044E\u0447\u0438\u0442\u044C TurboDog",
    utilEnableTurbodog: "\u0412\u043A\u043B\u044E\u0447\u0438\u0442\u044C TurboDog",
    utilDisablingTurbodog: "\u041E\u0442\u043A\u043B\u044E\u0447\u0430\u044E TurboDog ({id})\u2026",
    utilTurbodogDisabled: "TurboDog \u043E\u0442\u043A\u043B\u044E\u0447\u0451\u043D",
    utilTurbodogSkip: "TurboDog ({id}) \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D \u0438\u043B\u0438 \u0443\u0436\u0435 \u0432\u044B\u043A\u043B\u044E\u0447\u0435\u043D \u2014 \u043F\u0440\u043E\u043F\u0443\u0441\u043A\u0430\u044E",
    utilInstallWifi: "\u0423\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u0442\u044C Wi\u2011Fi Manager",
    utilUninstallWifi: "\u0423\u0434\u0430\u043B\u0438\u0442\u044C Wi\u2011Fi Manager",
    utilWifiInstalling: "\u0421\u0442\u0430\u0432\u043B\u044E Wi\u2011Fi Manager {version}\u2026",
    utilWifiInstalled: "Wi\u2011Fi Manager {version} \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    utilWifiUninstalling: "\u0423\u0434\u0430\u043B\u044F\u044E Wi\u2011Fi Manager\u2026",
    utilWifiUninstalled: "Wi\u2011Fi Manager \u0443\u0434\u0430\u043B\u0451\u043D",
    utilWifiGranting: "\u0412\u044B\u0434\u0430\u044E \u043F\u0440\u0430\u0432\u0430 Wi\u2011Fi Manager\u2026",
    utilWifiFail: "Wi\u2011Fi Manager: {error}",
    utilWifiSkip: "Wi\u2011Fi Manager \u043D\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D \u2014 \u043F\u0440\u043E\u043F\u0443\u0441\u043A\u0430\u044E \u0443\u0434\u0430\u043B\u0435\u043D\u0438\u0435",
    wifiInstalling: "\u0421\u0442\u0430\u0432\u043B\u044E Wi\u2011Fi Manager {version}\u2026",
    wifiInstalled: "Wi\u2011Fi Manager {version} \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    wifiFail: "Wi\u2011Fi Manager \u043D\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u043B\u0441\u044F: {error}",
    wifiUpdating: "Wi\u2011Fi Manager \u0443\u0436\u0435 \u0435\u0441\u0442\u044C \u2014 \u043E\u0431\u043D\u043E\u0432\u043B\u044F\u044E \u0447\u0435\u0440\u0435\u0437 \u0443\u0434\u0430\u043B\u0435\u043D\u0438\u0435\u2026",
    packageUpdating: "\u0423\u0436\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D\u043E \u2014 \u043E\u0431\u043D\u043E\u0432\u043B\u044F\u044E \u0447\u0435\u0440\u0435\u0437 \u0443\u0434\u0430\u043B\u0435\u043D\u0438\u0435\u2026",
    utilInstallAuto: "\u0423\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u0442\u044C \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440",
    utilUninstallAuto: "\u0423\u0434\u0430\u043B\u0438\u0442\u044C \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440",
    utilAutoInstalling: "\u0421\u0442\u0430\u0432\u043B\u044E \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 {version}\u2026",
    utilAutoInstalled: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 {version} \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    utilAutoUninstalling: "\u0423\u0434\u0430\u043B\u044F\u044E \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440\u2026",
    utilAutoUninstalled: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 \u0443\u0434\u0430\u043B\u0451\u043D",
    utilAutoGranting: "\u0412\u044B\u0434\u0430\u044E \u043F\u0440\u0430\u0432\u0430 \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440\u0430\u2026",
    utilAutoBackground: "\u0412\u043A\u043B\u044E\u0447\u0430\u044E \u0440\u0430\u0431\u043E\u0442\u0443 \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440\u0430 \u0432 \u0444\u043E\u043D\u0435\u2026",
    utilAutoFail: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440: {error}",
    utilAutoSkip: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 \u043D\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D \u2014 \u043F\u0440\u043E\u043F\u0443\u0441\u043A\u0430\u044E \u0443\u0434\u0430\u043B\u0435\u043D\u0438\u0435",
    autoInstalling: "\u0421\u0442\u0430\u0432\u043B\u044E \u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 {version}\u2026",
    autoInstalled: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 {version} \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D",
    autoFail: "\u0410\u0432\u0442\u043E\u043C\u0430\u0442\u0438\u0437\u0430\u0442\u043E\u0440 \u043D\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u043B\u0441\u044F: {error}",
    utilPkgMissing: "\u041F\u0430\u043A\u0435\u0442 {id} \u043D\u0430 \u0413\u0423 \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D",
    utilPkgEnabled: "{label}: \u0432\u043A\u043B\u044E\u0447\u0451\u043D",
    utilPkgDisabled: "{label}: \u0432\u044B\u043A\u043B\u044E\u0447\u0435\u043D",
    utilToggling: "{action}\u2026",
    utilToggleOk: "\u0413\u043E\u0442\u043E\u0432\u043E: {id} \u2192 {state}",
    utilToggleFail: "\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u0438\u0437\u043C\u0435\u043D\u0438\u0442\u044C {id}: {error}",
    utilStateOn: "\u0432\u043A\u043B\u044E\u0447\u0451\u043D",
    utilStateOff: "\u0432\u044B\u043A\u043B\u044E\u0447\u0435\u043D",
    utilDisablingOem: "\u041E\u0442\u043A\u043B\u044E\u0447\u0430\u044E \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay ({id})\u2026",
    utilEnablingOem: "\u0412\u043A\u043B\u044E\u0447\u0430\u044E \u0441\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay ({id})\u2026",
    utilOemDisabled: "\u0421\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay \u043E\u0442\u043A\u043B\u044E\u0447\u0451\u043D",
    utilOemEnabled: "\u0421\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay \u0441\u043D\u043E\u0432\u0430 \u0432\u043A\u043B\u044E\u0447\u0451\u043D",
    utilOemSkip: "\u0421\u0438\u0441\u0442\u0435\u043C\u043D\u044B\u0439 CarPlay ({id}) \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D \u2014 \u043F\u0440\u043E\u043F\u0443\u0441\u043A\u0430\u044E",
    utilReadingHotspot: "\u0427\u0438\u0442\u0430\u044E SoftAP \u0437\u0430\u043D\u043E\u0432\u043E\u2026",
    utilHotspotOk: "Hotspot: {ssid} / {pass}",
    utilHotspotFail: "\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u043F\u0440\u043E\u0447\u0438\u0442\u0430\u0442\u044C SoftAP ({error})",
    utilReportCollect: "\u0421\u043E\u0431\u0438\u0440\u0430\u044E \u0434\u0438\u0430\u0433\u043D\u043E\u0441\u0442\u0438\u0447\u0435\u0441\u043A\u0438\u0439 \u043E\u0442\u0447\u0451\u0442 \u0441 \u0413\u0423\u2026",
    utilReportUpload: "\u041E\u0442\u043F\u0440\u0430\u0432\u043B\u044F\u044E \u043E\u0442\u0447\u0451\u0442 \u043D\u0430 \u0441\u0435\u0440\u0432\u0435\u0440\u2026",
    utilReportOk: "\u041E\u0442\u0447\u0451\u0442 \u043E\u0442\u043F\u0440\u0430\u0432\u043B\u0435\u043D \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0443 (id {id}, {kb} \u041A\u0411)",
    utilReportFail: "\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u043E\u0442\u043F\u0440\u0430\u0432\u0438\u0442\u044C \u043E\u0442\u0447\u0451\u0442: {error}",
    utilReportEmpty: "\u0412 logcat \u043D\u0435\u0442 \u0441\u0432\u0435\u0436\u0438\u0445 \u0441\u0442\u0440\u043E\u043A JePlay. \u041F\u043E\u043F\u0440\u043E\u0431\u0443\u0439\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u044C\u0441\u044F \u0432 \u043F\u0440\u0438\u043B\u043E\u0436\u0435\u043D\u0438\u0438 \u0438 \u043F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435.",
    utilNeedConnect: "\u0421\u043D\u0430\u0447\u0430\u043B\u0430 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u0435 \u0443\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u043E",
    utilDiag: "\u0414\u0438\u0430\u0433\u043D\u043E\u0441\u0442\u0438\u043A\u0430 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0435\u043D\u0438\u044F",
    utilDiagCollecting: "\u0421\u043B\u0443\u0448\u0430\u044E logcat\u2026 \u0421\u0435\u0439\u0447\u0430\u0441 \u043F\u043E\u043F\u0440\u043E\u0431\u0443\u0439\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u044C\u0441\u044F \u0432 JePlay \u043D\u0430 \u0413\u0423.",
    utilDiagCollectTick: "\u0421\u0431\u043E\u0440 logcat\u2026 ({n} \u0444\u0440\u0430\u0433\u043C., {kb} \u041A\u0411)",
    utilDiagFinish: "\u0417\u0430\u0432\u0435\u0440\u0448\u0438\u0442\u044C \u0430\u043D\u0430\u043B\u0438\u0437",
    utilDiagSend: "\u041E\u0442\u043F\u0440\u0430\u0432\u0438\u0442\u044C \u043B\u043E\u0433\u0438 \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0443",
    utilDiagAnalyzing: "\u0420\u0430\u0437\u0431\u0438\u0440\u0430\u044E logcat\u2026",
    utilDiagNoJeplay: "JePlay \u043D\u0430 \u0413\u0423 \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D \u2014 \u0441\u043D\u0430\u0447\u0430\u043B\u0430 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u0438\u0442\u0435 \u043F\u0440\u0438\u043B\u043E\u0436\u0435\u043D\u0438\u0435 \u0438 \u043F\u043E\u043F\u0440\u043E\u0431\u0443\u0439\u0442\u0435 \u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u044C\u0441\u044F.",
    utilDiagDoneTitle: "\u0420\u0435\u0437\u0443\u043B\u044C\u0442\u0430\u0442",
    utilDiagSendOk: "\u041B\u043E\u0433\u0438 \u0441\u043E\u0445\u0440\u0430\u043D\u0435\u043D\u044B \u043D\u0430 \u0441\u0435\u0440\u0432\u0435\u0440\u0435. \u041F\u0435\u0440\u0435\u0434\u0430\u0439\u0442\u0435 \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0443 \u043A\u043E\u0434: {code}",
    utilDiagSendNeedSession: "\u041D\u0435\u0442 Remote debug ID \u2014 \u043B\u043E\u0433\u0438 \u0432\u0441\u0451 \u0440\u0430\u0432\u043D\u043E \u0437\u0430\u0433\u0440\u0443\u0436\u0435\u043D\u044B (id {id}). \u041B\u0443\u0447\u0448\u0435 \u043F\u0435\u0440\u0435\u043F\u043E\u0434\u043A\u043B\u044E\u0447\u0438\u0442\u0435\u0441\u044C, \u0447\u0442\u043E\u0431\u044B \u0431\u044B\u043B ID \u0441\u0435\u0441\u0441\u0438\u0438.",
    utilDiagReason: "\u0412\u0435\u0440\u043E\u044F\u0442\u043D\u0430\u044F \u043F\u0440\u0438\u0447\u0438\u043D\u0430",
    utilDiagWhatToDo: "\u0427\u0442\u043E \u0441\u0434\u0435\u043B\u0430\u0442\u044C"
  },
  en: {
    waitingConnect: "Waiting for connection\u2026",
    updateOver: "Update in place",
    install: "Install",
    installed: "installed",
    checkingInstalled: "Checking whether JePlay is installed\u2026",
    notInstalled: "JePlay not found on the head unit \u2014 ready for a fresh install.",
    alreadyInstalled: "JePlay already installed: {label}",
    uninstalling: "Uninstalling {id}\u2026",
    emptyUninstallUser0: "(empty pm uninstall --user 0 response)",
    emptyUninstall: "(empty pm uninstall response)",
    uninstallFailed: "Could not uninstall JePlay over ADB. Remove it manually: Settings \u2192 Apps \u2192 JePlay \u2192 Uninstall, then try again.",
    stillInstalled: "Package is still present after uninstall",
    uninstalled: "JePlay uninstalled",
    enterData: "Enter the values above",
    copy: "Copy",
    copied: "Copied",
    selectManually: "Select manually",
    webusbUnavailable: "WebUSB is unavailable. Open this page in Chrome over https:// or http://localhost",
    needSecureContext: "Secure context required: https:// or http://localhost (not file://)",
    pickDevice: "Choose a device\u2026",
    openingPicker: "Opening Chrome USB device picker\u2026",
    deviceNotSelected: "No device selected",
    connecting: "Connecting\u2026",
    deviceLabel: "Device: {serial}",
    noSerial: "(no serial)",
    confirmRsa: "If the head unit asks for an RSA key \u2014 confirm access",
    connected: "Connected: {serial}",
    adbReady: "ADB is ready.",
    chooseReinstallOrUpdate: "Choose: uninstall and reinstall, or update in place.",
    pressInstall: "Press Install.",
    disconnected: "Disconnected",
    readingVersion: "Reading {url}\u2026",
    badVersion: "No recognizable version in version.txt",
    siteVersion: "Site version: {version}",
    downloading: "Downloading {url}\u2026",
    downloadRetry: "Download failed ({message}) \u2014 retry {attempt}/{total}\u2026",
    downloadFailedNetwork: "Could not download the file from the site (network / timeout). Check your connection and reload the page.",
    apkTooSmall: "Downloaded APK is too small \u2014 check the file on the server",
    apkSize: "APK {name}: {mb} MB",
    uploading: "Uploading \u2192 {path} ({kb} KB)",
    helperMissing: "Helper localinstall.apk not found on the site (HTTP {status})",
    tryingPmInstall: "Trying pm install\u2026",
    emptyPmInstall: "(empty pm install response)",
    shellSocketFallback: "ADB rejected the command (Socket open failed) \u2014 retrying via a temporary sh script\u2026",
    firmwareBlocks: "Firmware blocks pm install \u2014 installing via PackageInstaller.Session\u2026",
    pmFailedTrySession: "pm install failed \u2014 trying PackageInstaller.Session\u2026",
    emptyLocalInstall: "(empty LocalInstall response)",
    confirmOnCar: "Confirm the install dialog on the car screen, then try again.",
    installFailed: "Install failed (Restriction / PackageInstaller).",
    grantUnknownApps: "Allowing JePlay to install updates (unknown apps)\u2026",
    notConfirmed: "not confirmed",
    unknownAppsHint: "  In-app update may still open Settings \u2014 open the APK from Downloads.",
    grantingRuntime: "Granting runtime permissions\u2026",
    grantingAppops: "Granting appops\u2026",
    openNetwork: "(open network)",
    readingSoftAp: "Reading SoftAP (SSID/password) over ADB\u2026",
    softApUnread: "SoftAP not read ({error}). You can enter the password in JePlay from the iPhone.",
    noResponse: "no response",
    softApWritten: "Wrote SoftAP settings \u2192 {path} (JePlay will pick them up on launch)",
    connectFirst: "Connect a device first",
    reinstalling: "Reinstalling\u2026",
    installing: "Installing\u2026",
    nothingToUninstall: "Nothing to uninstall \u2014 JePlay is already absent.",
    packageMissing: "(package not found after install)",
    packageNotFound: "Package ru.jeplay.app not found after install",
    done: "Done",
    softApOk: " SoftAP \u201C{ssid}\u201D saved into JePlay \u2014 open the app on the head unit.",
    softApFail: " Could not read SoftAP from the head unit \u2014 enter the password in JePlay from the iPhone.",
    reinstalled: "reinstalled",
    installedWord: "installed",
    success: "Success: JePlay {version}",
    installError: "Install error: {message}",
    openHttps: "Open via http://localhost or https://",
    fileProtocol: "WebUSB does not work with file:// \u2014 run a local server or open the site over HTTPS.",
    debugSession: "Remote debug ID: {id}",
    debugCmd: "Remote debug \u2192 {cmd}",
    debugFailed: "Remote debug unavailable: {error}",
    utilities: "Utilities",
    utilDisableCarplay: "Disable system CarPlay",
    utilEnableCarplay: "Enable system CarPlay",
    utilDisableDrivelabs: "Disable DriveLabs navigator",
    utilEnableDrivelabs: "Enable DriveLabs navigator",
    utilDisableMaps: "Disable Yandex Maps",
    utilEnableMaps: "Enable Yandex Maps",
    utilDisableTurbodog: "Disable TurboDog",
    utilEnableTurbodog: "Enable TurboDog",
    utilDisablingTurbodog: "Disabling TurboDog ({id})\u2026",
    utilTurbodogDisabled: "TurboDog disabled",
    utilTurbodogSkip: "TurboDog ({id}) not found or already disabled \u2014 skipped",
    utilInstallWifi: "Install Wi\u2011Fi Manager",
    utilUninstallWifi: "Uninstall Wi\u2011Fi Manager",
    utilWifiInstalling: "Installing Wi\u2011Fi Manager {version}\u2026",
    utilWifiInstalled: "Wi\u2011Fi Manager {version} installed",
    utilWifiUninstalling: "Uninstalling Wi\u2011Fi Manager\u2026",
    utilWifiUninstalled: "Wi\u2011Fi Manager uninstalled",
    utilWifiGranting: "Granting Wi\u2011Fi Manager permissions\u2026",
    utilWifiFail: "Wi\u2011Fi Manager: {error}",
    utilWifiSkip: "Wi\u2011Fi Manager is not installed \u2014 skip uninstall",
    wifiInstalling: "Installing Wi\u2011Fi Manager {version}\u2026",
    wifiInstalled: "Wi\u2011Fi Manager {version} installed",
    wifiFail: "Wi\u2011Fi Manager install failed: {error}",
    wifiUpdating: "Wi\u2011Fi Manager already present \u2014 updating via uninstall\u2026",
    packageUpdating: "Already installed \u2014 updating via uninstall\u2026",
    utilInstallAuto: "Install Automatizator",
    utilUninstallAuto: "Uninstall Automatizator",
    utilAutoInstalling: "Installing Automatizator {version}\u2026",
    utilAutoInstalled: "Automatizator {version} installed",
    utilAutoUninstalling: "Uninstalling Automatizator\u2026",
    utilAutoUninstalled: "Automatizator uninstalled",
    utilAutoGranting: "Granting Automatizator permissions\u2026",
    utilAutoBackground: "Letting Automatizator run in the background\u2026",
    utilAutoFail: "Automatizator: {error}",
    utilAutoSkip: "Automatizator is not installed \u2014 skip uninstall",
    autoInstalling: "Installing Automatizator {version}\u2026",
    autoInstalled: "Automatizator {version} installed",
    autoFail: "Automatizator install failed: {error}",
    utilPkgMissing: "Package {id} not found on the head unit",
    utilPkgEnabled: "{label}: enabled",
    utilPkgDisabled: "{label}: disabled",
    utilToggling: "{action}\u2026",
    utilToggleOk: "Done: {id} \u2192 {state}",
    utilToggleFail: "Could not change {id}: {error}",
    utilStateOn: "enabled",
    utilStateOff: "disabled",
    utilDisablingOem: "Disabling system CarPlay ({id})\u2026",
    utilEnablingOem: "Enabling system CarPlay ({id})\u2026",
    utilOemDisabled: "System CarPlay disabled",
    utilOemEnabled: "System CarPlay re-enabled",
    utilOemSkip: "System CarPlay ({id}) not found \u2014 skipped",
    utilReadingHotspot: "Re-reading SoftAP\u2026",
    utilHotspotOk: "Hotspot: {ssid} / {pass}",
    utilHotspotFail: "Could not read SoftAP ({error})",
    utilReportCollect: "Collecting diagnostic report from the head unit\u2026",
    utilReportUpload: "Uploading report to the server\u2026",
    utilReportOk: "Report sent to developer (id {id}, {kb} KB)",
    utilReportFail: "Could not send report: {error}",
    utilReportEmpty: "No recent JePlay lines in logcat. Try connecting in the app, then retry.",
    utilNeedConnect: "Connect a device first",
    utilDiag: "Connection diagnostics",
    utilDiagCollecting: "Listening to logcat\u2026 Try connecting in JePlay on the head unit now.",
    utilDiagCollectTick: "Collecting logcat\u2026 ({n} chunks, {kb} KB)",
    utilDiagFinish: "Finish analysis",
    utilDiagSend: "Send logs to developer",
    utilDiagAnalyzing: "Analyzing logcat\u2026",
    utilDiagNoJeplay: "JePlay is not installed \u2014 install it first and try connecting.",
    utilDiagDoneTitle: "Result",
    utilDiagSendOk: "Logs saved on the server. Tell the developer this code: {code}",
    utilDiagSendNeedSession: "No Remote debug ID \u2014 logs were still uploaded (id {id}). Reconnect so a session ID is available.",
    utilDiagReason: "Likely cause",
    utilDiagWhatToDo: "What to do"
  }
};
function t(key, vars) {
  let s = STRINGS[LANG][key] ?? STRINGS.ru[key] ?? String(key);
  if (vars) {
    for (const [k, v] of Object.entries(vars)) {
      s = s.split(`{${k}}`).join(String(v));
    }
  }
  return s;
}
var actionBtn = $("action-btn");
var disconnectBtn = $("disconnect-btn");
var utilitiesBtn = $("utilities-btn");
var statusPill = $("status-pill");
var logEl = $("log");
var finalBanner = $("final-banner");
var existingPanel = $("existing-panel");
var existingVersionEl = $("existing-version");
var reinstallBtn = $("reinstall-btn");
var softapPanel = $("softap-panel");
var softapSsidEl = $("softap-ssid");
var softapPassEl = $("softap-pass");
var passwordOut = $("password-out");
var utilModal = $("util-modal");
var utilModalLog = $("util-modal-log");
var utilCarplayBtn = $("util-carplay-btn");
var utilDrivelabsBtn = $("util-drivelabs-btn");
var utilMapsBtn = $("util-maps-btn");
var utilTurbodogBtn = $("util-turbodog-btn");
var utilWifiBtn = $("util-wifi-btn");
var utilAutoBtn = $("util-auto-btn");
var utilHotspotBtn = $("util-hotspot-btn");
var utilDiagBtn = $("util-diag-btn");
var utilDiagPanel = $("util-diag-panel");
var utilDiagProgress = $("util-diag-progress");
var utilDiagStatus = $("util-diag-status");
var utilDiagFinish = $("util-diag-finish");
var utilDiagSend = $("util-diag-send");
var utilDiagResult = $("util-diag-result");
var utilReportBtn = $("util-report-btn");
var diagState = {
  timer: null,
  chunks: [],
  running: false,
  result: null,
  text: ""
};
var adb = null;
var connection = null;
var busy = false;
var installedPackage = null;
var debugSessionId = null;
var debugPollTimer = null;
var debugBusy = false;
function debugApiUrl(name) {
  const base = location.pathname.includes("/en/") ? "../debug/" : "debug/";
  return new URL(base + name, location.href).href;
}
async function debugPost(name, body) {
  const res = await fetch(debugApiUrl(name), {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
    cache: "no-store"
  });
  const raw = await res.text();
  let data = {};
  try {
    data = raw ? JSON.parse(raw) : {};
  } catch {
    const snippet = raw.replace(/\s+/g, " ").trim().slice(0, 160);
    throw new Error(`debug ${name}: HTTP ${res.status} (not JSON${snippet ? `: ${snippet}` : ""})`);
  }
  if (!res.ok || data?.ok === false) {
    throw new Error(data?.error || `debug ${name}: HTTP ${res.status}`);
  }
  return data;
}
async function startRemoteDebug(serial) {
  stopRemoteDebug();
  try {
    const data = await debugPost("register.php", {
      serial: serial || "",
      lang: LANG,
      page: location.pathname
    });
    debugSessionId = String(data.id || "");
    if (!debugSessionId) {
      log(t("debugFailed", { error: "empty id from server" }), "err");
      return;
    }
    log(t("debugSession", { id: debugSessionId }), "ok");
    debugPollTimer = setInterval(() => {
      pollRemoteDebug().catch(() => {
      });
    }, 2e3);
    await pollRemoteDebug();
  } catch (error) {
    const message = String(error?.message || error);
    console.warn("remote debug register failed", error);
    log(t("debugFailed", { error: message }), "err");
  }
}
function stopRemoteDebug() {
  if (debugPollTimer) {
    clearInterval(debugPollTimer);
    debugPollTimer = null;
  }
  const id = debugSessionId;
  debugSessionId = null;
  if (id) {
    debugPost("offline.php", { id }).catch(() => {
    });
  }
}
async function pollRemoteDebug() {
  if (!debugSessionId || !adb || debugBusy || busy) return;
  const data = await debugPost("poll.php", { id: debugSessionId });
  const commands = Array.isArray(data.commands) ? data.commands : [];
  if (!commands.length) return;
  debugBusy = true;
  try {
    for (const item of commands) {
      const cmdId = String(item?.id || "");
      const cmd = String(item?.cmd || "").trim();
      if (!cmdId || !cmd) continue;
      log(t("debugCmd", { cmd }), "dim");
      let output = "";
      let error = null;
      try {
        output = await shell(cmd);
      } catch (e) {
        error = String(e?.message || e);
        output = error;
        log(error, "err");
      }
      await debugPost("result.php", {
        id: debugSessionId,
        cmdId,
        cmd,
        output,
        error
      });
    }
  } finally {
    debugBusy = false;
  }
}
function setStatus(text, kind = "") {
  statusPill.textContent = text;
  statusPill.className = `status-pill${kind ? ` ${kind}` : ""}`;
}
function log(line, kind = "") {
  const span = document.createElement("span");
  if (kind) span.className = kind;
  span.textContent = `${line}
`;
  if (logEl.textContent === t("waitingConnect") || logEl.dataset.idle === "1") {
    logEl.textContent = "";
    delete logEl.dataset.idle;
  }
  logEl.appendChild(span);
  logEl.scrollTop = logEl.scrollHeight;
}
function showFinal(ok, message) {
  finalBanner.className = `final-banner show ${ok ? "ok" : "err"}`;
  finalBanner.textContent = message;
}
function setConnectedUi(on) {
  if (!on) {
    actionBtn.textContent = "Connect";
    closeUtilitiesModal();
  } else if (installedPackage) {
    actionBtn.textContent = t("updateOver");
  } else {
    actionBtn.textContent = t("install");
  }
  actionBtn.disabled = false;
  disconnectBtn.disabled = !on;
  if (utilitiesBtn) {
    utilitiesBtn.hidden = !on;
    utilitiesBtn.disabled = !on || busy;
    utilitiesBtn.textContent = t("utilities");
  }
  if (reinstallBtn) reinstallBtn.disabled = !on || busy;
}
function hideExistingPanel() {
  installedPackage = null;
  if (existingPanel) existingPanel.hidden = true;
  if (existingVersionEl) existingVersionEl.textContent = "";
}
function showExistingPanel(info) {
  installedPackage = info;
  if (!existingPanel || !existingVersionEl) return;
  existingVersionEl.textContent = info.versionName || info.versionCode || t("installed");
  existingPanel.hidden = false;
}
async function probeInstalledPackage() {
  const pathOut = await shell(`pm path ${PACKAGE_ID} 2>&1 || true`);
  const path = pathOut.split(/\r?\n/).map((s) => s.trim()).find((s) => /^package:/i.test(s))?.replace(/^package:/i, "")?.trim();
  if (!path) return null;
  const dump = await shell(`dumpsys package ${PACKAGE_ID} 2>&1 || true`);
  const versionName = dump.match(/versionName=(\S+)/)?.[1] || null;
  const versionCode = dump.match(/versionCode=(\d+)/)?.[1] || null;
  return { path, versionName, versionCode };
}
async function refreshInstalledPackageUi() {
  hideExistingPanel();
  if (!adb) return;
  log(t("checkingInstalled"), "dim");
  const info = await probeInstalledPackage();
  if (!info) {
    log(t("notInstalled"), "ok");
    setConnectedUi(true);
    return;
  }
  const label = info.versionName || info.versionCode || "?";
  log(t("alreadyInstalled", { label }), "ok");
  showExistingPanel(info);
  setConnectedUi(true);
}
async function uninstallInstalledPackage() {
  log(t("uninstalling", { id: PACKAGE_ID }), "dim");
  let out = await shell(`pm uninstall --user 0 ${PACKAGE_ID} 2>&1 || true`);
  log(out.trim() || t("emptyUninstallUser0"), "dim");
  if (!/Success/i.test(out)) {
    out = await shell(`pm uninstall ${PACKAGE_ID} 2>&1 || true`);
    log(out.trim() || t("emptyUninstall"), "dim");
  }
  if (!/Success/i.test(out)) {
    throw new Error(
      "\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u0443\u0434\u0430\u043B\u0438\u0442\u044C JePlay \u043F\u043E ADB. \u0423\u0434\u0430\u043B\u0438\u0442\u0435 \u0432\u0440\u0443\u0447\u043D\u0443\u044E: \u041D\u0430\u0441\u0442\u0440\u043E\u0439\u043A\u0438 \u2192 \u041F\u0440\u0438\u043B\u043E\u0436\u0435\u043D\u0438\u044F \u2192 JePlay \u2192 \u0423\u0434\u0430\u043B\u0438\u0442\u044C, \u0437\u0430\u0442\u0435\u043C \u043F\u043E\u0432\u0442\u043E\u0440\u0438\u0442\u0435 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043A\u0443."
    );
  }
  const still = await shell(`pm path ${PACKAGE_ID} 2>&1 || true`);
  if (/package:/i.test(still)) {
    throw new Error(t("stillInstalled"));
  }
  log(t("uninstalled"), "ok");
  await enableOemCarplayAfterUninstall();
  hideExistingPanel();
  setConnectedUi(true);
}
function normalizeVersion(text) {
  const line = text.split(/\r?\n/).map((s) => s.trim()).find((s) => s && !s.startsWith("#"));
  if (!line) return null;
  const match = line.match(/(?<![0-9])v?(\d+(?:\.\d+)+)/);
  return match ? match[1] : null;
}
function passwordV1(digits) {
  if (!/^\d{6,7}$/.test(digits)) return null;
  return String(BigInt(digits) * 802018n).slice(-6).padStart(6, "0");
}
function passwordV2(productId, rand) {
  if (!/^\d{6,20}$/.test(productId) || !/^\d{4}$/.test(rand)) return null;
  const value = V2_K * BigInt(productId) * BigInt(rand) % 1000000n;
  return value.toString().padStart(6, "0");
}
function refreshPassword() {
  const active = document.querySelector(".calc-tabs button.active")?.dataset.ver || "1";
  let password = null;
  if (active === "1") {
    password = passwordV1($("id-v1").value.trim());
  } else {
    password = passwordV2($("id-v2").value.trim(), $("rand-v2").value.trim());
  }
  if (!password) {
    passwordOut.className = "password-out empty";
    passwordOut.textContent = t("enterData");
    return;
  }
  passwordOut.className = "password-out";
  passwordOut.innerHTML = `<span>${password}</span><button type="button" class="btn btn-secondary" id="copy-pw" style="min-height:36px;padding:8px 12px;font-size:0.8rem">${t("copy")}</button>`;
  $("copy-pw").onclick = async () => {
    try {
      await navigator.clipboard.writeText(password);
      $("copy-pw").textContent = t("copied");
    } catch {
      $("copy-pw").textContent = t("selectManually");
    }
  };
}
document.querySelectorAll(".calc-tabs button").forEach((button) => {
  button.addEventListener("click", () => {
    document.querySelectorAll(".calc-tabs button").forEach((b) => {
      b.classList.toggle("active", b === button);
      b.setAttribute("aria-selected", b === button ? "true" : "false");
    });
    $("calc-v1").classList.toggle("hidden", button.dataset.ver !== "1");
    $("calc-v2").classList.toggle("hidden", button.dataset.ver !== "2");
    refreshPassword();
  });
});
["id-v1", "id-v2", "rand-v2"].forEach((id) => {
  $(id)?.addEventListener("input", refreshPassword);
});
async function shellRaw(command) {
  if (adb.subprocess.spawnAndWaitLegacy) {
    return await adb.subprocess.spawnAndWaitLegacy(command);
  }
  if (adb.subprocess.spawnWaitText) {
    return await adb.subprocess.spawnWaitText(command);
  }
  const process = await adb.subprocess.spawn(command);
  const chunks = [];
  const reader = process.stdout.getReader();
  const decoder = new TextDecoder();
  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    chunks.push(decoder.decode(value, { stream: true }));
  }
  chunks.push(decoder.decode());
  try {
    await process.exit;
  } catch (_) {
  }
  return chunks.join("");
}
function isSocketOpenFailed(errorOrOutput) {
  return /Socket open failed/i.test(String(errorOrOutput?.message || errorOrOutput || ""));
}
function utf8ToBase64(text) {
  const bytes = new TextEncoder().encode(text);
  let binary = "";
  for (let i = 0; i < bytes.length; i += 1) binary += String.fromCharCode(bytes[i]);
  return btoa(binary);
}
async function runViaTempScript(scriptBody) {
  const remote = `/data/local/tmp/jeplay-run-${Date.now()}-${Math.floor(Math.random() * 1e6)}.sh`;
  const body = scriptBody.endsWith("\n") ? scriptBody : `${scriptBody}
`;
  const b64 = utf8ToBase64(body);
  await shellRaw(
    `(echo ${b64} | base64 -d > "${remote}" 2>/dev/null) || (echo ${b64} | toybox base64 -d > "${remote}"); chmod 755 "${remote}"`
  );
  try {
    return await shellRaw(`sh "${remote}"`);
  } finally {
    await shellRaw(`rm -f "${remote}"`).catch(() => "");
  }
}
async function shell(command) {
  try {
    const output = await shellRaw(command);
    if (isSocketOpenFailed(output) && String(output).trim().length < 120) {
      log(t("shellSocketFallback"), "dim");
      return await runViaTempScript(`#!/system/bin/sh
${command}
`);
    }
    return output;
  } catch (error) {
    if (!isSocketOpenFailed(error)) throw error;
    log(t("shellSocketFallback"), "dim");
    return await runViaTempScript(`#!/system/bin/sh
${command}
`);
  }
}
async function connectDevice() {
  trackGoal("connect_click");
  const Manager = AdbDaemonWebUsbDeviceManager.BROWSER;
  if (!Manager) {
    throw new Error(t("webusbUnavailable"));
  }
  if (!window.isSecureContext) {
    throw new Error(t("needSecureContext"));
  }
  setStatus(t("pickDevice"), "busy");
  log(t("openingPicker"), "dim");
  const device = await Manager.requestDevice();
  if (!device) {
    throw new Error(t("deviceNotSelected"));
  }
  setStatus(t("connecting"), "busy");
  log(t("deviceLabel", { serial: device.serial || t("noSerial") }));
  log(t("confirmRsa"), "dim");
  connection = await device.connect();
  const credentialStore = new AdbWebCredentialStore(CREDENTIAL_STORE_NAME);
  adb = new Adb(
    await AdbDaemonTransport.authenticate({
      serial: device.serial,
      connection,
      credentialStore
    })
  );
  setStatus(t("connected", { serial: device.serial || "ADB" }), "ok");
  log(t("adbReady"), "ok");
  await startRemoteDebug(device.serial || "");
  await refreshInstalledPackageUi();
  if (installedPackage) {
    log(t("chooseReinstallOrUpdate"), "dim");
  } else {
    log(t("pressInstall"), "ok");
  }
}
async function disconnectDevice() {
  stopRemoteDebug();
  try {
    await adb?.close?.();
  } catch (_) {
  }
  try {
    await connection?.close?.();
  } catch (_) {
  }
  adb = null;
  connection = null;
  hideExistingPanel();
  hideSoftApPanel();
  setConnectedUi(false);
  setStatus(t("disconnected"));
  log(t("disconnected"), "dim");
}
async function fetchBinary(url, label, { attempts = 3 } = {}) {
  let lastError = null;
  for (let attempt = 1; attempt <= attempts; attempt++) {
    try {
      const res = await fetch(url, { cache: "no-store" });
      if (!res.ok) throw new Error(`${label}: HTTP ${res.status}`);
      return new Uint8Array(await res.arrayBuffer());
    } catch (error) {
      lastError = error;
      const message = String(error?.message || error);
      if (attempt < attempts) {
        log(t("downloadRetry", { message, attempt, total: attempts }), "dim");
        await new Promise((resolve) => setTimeout(resolve, 800 * attempt));
        continue;
      }
      if (/failed to fetch|networkerror|load failed/i.test(message)) {
        throw new Error(t("downloadFailedNetwork"));
      }
      throw error instanceof Error ? error : new Error(message);
    }
  }
  throw lastError instanceof Error ? lastError : new Error(String(lastError));
}
async function fetchLatestRelease() {
  log(t("readingVersion", { url: VERSION_URL }), "dim");
  const versionText = new TextDecoder().decode(await fetchBinary(VERSION_URL, "version.txt"));
  const version = normalizeVersion(versionText);
  if (!version) throw new Error(t("badVersion"));
  const apkName = `JePlay-${version}.apk`;
  const apkUrl = new URL(apkName, DOWNLOAD_BASE).href;
  log(t("siteVersion", { version }));
  log(t("downloading", { url: apkUrl }), "dim");
  const buffer2 = await fetchBinary(apkUrl, `APK (${apkName})`);
  if (buffer2.byteLength < 1024) throw new Error(t("apkTooSmall"));
  log(t("apkSize", { name: apkName, mb: (buffer2.byteLength / (1024 * 1024)).toFixed(2) }));
  return { version, apkName, buffer: buffer2 };
}
function bufferToStream(buffer2) {
  return new ReadableStream({
    start(controller) {
      controller.enqueue(buffer2);
      controller.close();
    }
  });
}
async function pushBuffer(buffer2, remotePath) {
  log(t("uploading", { path: remotePath, kb: (buffer2.byteLength / 1024).toFixed(0) }), "dim");
  const sync = await adb.sync();
  try {
    await sync.write({
      filename: remotePath,
      file: bufferToStream(buffer2)
    });
  } finally {
    try {
      if (typeof sync.dispose === "function") await sync.dispose();
      else if (typeof sync.close === "function") await sync.close();
    } catch (_) {
    }
  }
  await shell(`chmod 644 "${remotePath}"`);
}
async function pushAndInstall(buffer2, { packageId = null } = {}) {
  let helper;
  try {
    helper = await fetchBinary(HELPER_URL, "localinstall.apk");
  } catch (error) {
    const message = String(error?.message || error);
    const http = message.match(/HTTP\s+(\d+)/i);
    if (http) throw new Error(t("helperMissing", { status: http[1] }));
    throw error;
  }
  const cleanup = () => shell(`rm -f "${REMOTE_TARGET}" "${REMOTE_HELPER}"`).catch(() => "");
  async function runLocalInstall() {
    const output2 = await shell(
      `CLASSPATH=${REMOTE_HELPER} /system/bin/app_process /system/bin LocalInstall ${REMOTE_TARGET} 120 2>&1 || true`
    );
    log(output2.trim() || t("emptyLocalInstall"));
    const statusMatch = output2.match(/LOCALINSTALL_STATUS=(-?\d+)/);
    return {
      output: output2,
      statusMatch,
      status: statusMatch ? Number(statusMatch[1]) : null,
      message: output2.match(/LOCALINSTALL_MESSAGE=(.*)/)?.[1]?.trim() || "",
      exception: output2.match(/LOCALINSTALL_EXCEPTION=(.*)/)?.[1]?.trim() || ""
    };
  }
  await pushBuffer(buffer2, REMOTE_TARGET);
  await pushBuffer(helper, REMOTE_HELPER);
  log(t("tryingPmInstall"), "dim");
  let output = await shell(`pm install -r -g "${REMOTE_TARGET}" 2>&1 || true`);
  log(output.trim() || t("emptyPmInstall"), "dim");
  if (/Success/i.test(output)) {
    await cleanup();
    return;
  }
  if (/Restriction prevents installing/i.test(output)) {
    log(t("firmwareBlocks"), "dim");
  } else {
    log(t("pmFailedTrySession"), "dim");
  }
  let result = await runLocalInstall();
  if (result.status === 0) {
    await cleanup();
    return;
  }
  const alreadyExists = Boolean(packageId) && (/ALREADY_EXISTS|INSTALL_FAILED_ALREADY_EXISTS/i.test(
    `${result.output}
${result.message}
${result.exception}`
  ) || result.status === -6);
  if (alreadyExists) {
    log(t("packageUpdating"), "dim");
    const keepData = packageId === AUTO_PACKAGE_ID ? " -k" : "";
    await shell(`pm uninstall${keepData} --user 0 ${packageId} 2>&1 || true`);
    await shell(`pm uninstall${keepData} ${packageId} 2>&1 || true`);
    await pushBuffer(buffer2, REMOTE_TARGET);
    await pushBuffer(helper, REMOTE_HELPER);
    result = await runLocalInstall();
    if (result.status === 0) {
      await cleanup();
      return;
    }
  }
  await cleanup();
  if (result.status === 1 && /PENDING_USER_ACTION/i.test(result.output + result.message)) {
    throw new Error(t("confirmOnCar"));
  }
  throw new Error(
    [
      t("installFailed"),
      result.status != null ? `status=${result.status}` : null,
      result.message || null,
      result.exception || null,
      !result.statusMatch ? result.output.trim().slice(0, 500) : null
    ].filter(Boolean).join("\n")
  );
}
async function grantInstallUnknownApps() {
  log(t("grantUnknownApps"), "dim");
  await shell(`appops set ${PACKAGE_ID} REQUEST_INSTALL_PACKAGES allow 2>&1 || true`);
  await shell(`cmd appops set ${PACKAGE_ID} REQUEST_INSTALL_PACKAGES allow 2>&1 || true`);
  const check = await shell(`appops get ${PACKAGE_ID} REQUEST_INSTALL_PACKAGES 2>&1 || true`);
  const trimmed = check.trim();
  if (/allow/i.test(trimmed)) {
    log(`  REQUEST_INSTALL_PACKAGES: ${trimmed}`, "ok");
    return true;
  }
  log(`  REQUEST_INSTALL_PACKAGES: ${trimmed || t("notConfirmed")}`, "dim");
  log(t("unknownAppsHint"), "dim");
  return false;
}
async function grantPermissions() {
  await grantInstallUnknownApps();
  log(t("grantingRuntime"), "dim");
  for (const permission of RUNTIME_GRANTS) {
    const out = await shell(`pm grant ${PACKAGE_ID} ${permission} 2>&1 || true`);
    const trimmed = out.trim();
    if (trimmed && !/Success|already/i.test(trimmed)) {
      log(`  ${permission}: ${trimmed}`, "dim");
    } else {
      log(`  ${permission}: ok`, "dim");
    }
  }
  log(t("grantingAppops"), "dim");
  for (const op of APPOPS) {
    if (op === "REQUEST_INSTALL_PACKAGES") continue;
    const out = await shell(`appops set ${PACKAGE_ID} ${op} allow 2>&1 || true`);
    const trimmed = out.trim();
    log(`  ${op}: ${trimmed || "ok"}`, "dim");
  }
}
async function fetchWifiManagerRelease() {
  log(t("readingVersion", { url: WIFI_VERSION_URL }), "dim");
  const versionText = new TextDecoder().decode(await fetchBinary(WIFI_VERSION_URL, "wifi-version.txt"));
  const version = normalizeVersion(versionText);
  if (!version) throw new Error(t("badVersion"));
  const apkName = `JePlay-WifiManager-${version}.apk`;
  const apkUrl = new URL(apkName, DOWNLOAD_BASE).href;
  log(t("downloading", { url: apkUrl }), "dim");
  const buffer2 = await fetchBinary(apkUrl, `APK (${apkName})`);
  if (buffer2.byteLength < 1024) throw new Error(t("apkTooSmall"));
  log(t("apkSize", { name: apkName, mb: (buffer2.byteLength / (1024 * 1024)).toFixed(2) }));
  return { version, apkName, buffer: buffer2 };
}
async function grantWifiPermissions(logger = log) {
  logger(t("utilWifiGranting"), "dim");
  for (const permission of WIFI_RUNTIME_GRANTS) {
    const out = await shell(`pm grant ${WIFI_PACKAGE_ID} ${permission} 2>&1 || true`);
    const trimmed = out.trim();
    if (trimmed && !/Success|already/i.test(trimmed)) {
      logger(`  ${permission}: ${trimmed}`, "dim");
    } else {
      logger(`  ${permission}: ok`, "dim");
    }
  }
  for (const op of WIFI_APPOPS) {
    const out = await shell(`appops set ${WIFI_PACKAGE_ID} ${op} allow 2>&1 || true`);
    logger(`  appops ${op}: ${out.trim() || "ok"}`, "dim");
    await shell(`cmd appops set ${WIFI_PACKAGE_ID} ${op} allow 2>&1 || true`);
  }
}
async function installWifiManager({ logger = log } = {}) {
  const { version, buffer: buffer2 } = await fetchWifiManagerRelease();
  logger(t("wifiInstalling", { version }), "dim");
  await pushAndInstall(buffer2, { packageId: WIFI_PACKAGE_ID });
  const check = await shell(`pm path ${WIFI_PACKAGE_ID} 2>&1 || true`);
  if (!/package:/i.test(check)) {
    throw new Error(t("packageMissing"));
  }
  await grantWifiPermissions(logger);
  logger(t("wifiInstalled", { version }), "ok");
  return version;
}
async function uninstallWifiManager({ logger = log } = {}) {
  if (!await packagePresent(WIFI_PACKAGE_ID)) {
    logger(t("utilWifiSkip"), "dim");
    return false;
  }
  logger(t("utilWifiUninstalling"), "dim");
  let out = await shell(`pm uninstall --user 0 ${WIFI_PACKAGE_ID} 2>&1 || true`);
  if (out.trim()) logger(out.trim(), "dim");
  if (await packagePresent(WIFI_PACKAGE_ID)) {
    out = await shell(`pm uninstall ${WIFI_PACKAGE_ID} 2>&1 || true`);
    if (out.trim()) logger(out.trim(), "dim");
  }
  if (await packagePresent(WIFI_PACKAGE_ID)) {
    throw new Error(t("stillInstalled"));
  }
  logger(t("utilWifiUninstalled"), "ok");
  return true;
}
var AUTO_RUNTIME_GRANTS = [
  "android.permission.BLUETOOTH_CONNECT",
  "android.permission.BLUETOOTH",
  "android.permission.READ_EXTERNAL_STORAGE",
  "android.permission.WRITE_EXTERNAL_STORAGE"
];
async function fetchAutomatizatorRelease() {
  log(t("readingVersion", { url: AUTO_VERSION_URL }), "dim");
  const versionText = new TextDecoder().decode(await fetchBinary(AUTO_VERSION_URL, "auto-version.txt"));
  const version = normalizeVersion(versionText);
  if (!version) throw new Error(t("badVersion"));
  const apkName = `JePlay-Automatizator-${version}.apk`;
  const apkUrl = new URL(apkName, DOWNLOAD_BASE).href;
  log(t("downloading", { url: apkUrl }), "dim");
  const buffer2 = await fetchBinary(apkUrl, `APK (${apkName})`);
  if (buffer2.byteLength < 1024) throw new Error(t("apkTooSmall"));
  log(t("apkSize", { name: apkName, mb: (buffer2.byteLength / (1024 * 1024)).toFixed(2) }));
  return { version, apkName, buffer: buffer2 };
}
async function grantAutomatizatorPermissions(logger = log) {
  logger(t("utilAutoGranting"), "dim");
  for (const permission of AUTO_RUNTIME_GRANTS) {
    const out = await shell(`pm grant ${AUTO_PACKAGE_ID} ${permission} 2>&1 || true`);
    const trimmed = out.trim();
    if (trimmed && !/Success|already/i.test(trimmed)) {
      logger(`  ${permission}: ${trimmed}`, "dim");
    } else {
      logger(`  ${permission}: ok`, "dim");
    }
  }
}
async function enableAutomatizatorBackground(logger = log) {
  logger(t("utilAutoBackground"), "dim");
  for (const op of ["RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"]) {
    const out2 = await shell(`appops set ${AUTO_PACKAGE_ID} ${op} allow 2>&1 || true`);
    logger(`  ${op}: ${out2.trim() || "ok"}`, "dim");
  }
  await shell(`cmd deviceidle whitelist +${AUTO_PACKAGE_ID} 2>&1 || dumpsys deviceidle whitelist +${AUTO_PACKAGE_ID} 2>&1 || true`);
  const listed = await shell(`dumpsys deviceidle whitelist 2>&1 | grep ${AUTO_PACKAGE_ID} || true`);
  logger(`  deviceidle: ${listed.trim() ? "ok" : "not listed"}`, "dim");
  const out = await shell(
    `am broadcast -n ${AUTO_PACKAGE_ID}/.BootReceiver -a ${AUTO_PACKAGE_ID}.action.START 2>&1 || true`
  );
  logger(`  start: ${/Broadcast completed/i.test(out) ? "ok" : out.trim() || "ok"}`, "dim");
}
async function installAutomatizator({ logger = log } = {}) {
  const { version, buffer: buffer2 } = await fetchAutomatizatorRelease();
  logger(t("autoInstalling", { version }), "dim");
  await pushAndInstall(buffer2, { packageId: AUTO_PACKAGE_ID });
  const check = await shell(`pm path ${AUTO_PACKAGE_ID} 2>&1 || true`);
  if (!/package:/i.test(check)) {
    throw new Error(t("packageMissing"));
  }
  await grantAutomatizatorPermissions(logger);
  await enableAutomatizatorBackground(logger);
  logger(t("autoInstalled", { version }), "ok");
  return version;
}
async function uninstallAutomatizator({ logger = log } = {}) {
  if (!await packagePresent(AUTO_PACKAGE_ID)) {
    logger(t("utilAutoSkip"), "dim");
    return false;
  }
  logger(t("utilAutoUninstalling"), "dim");
  let out = await shell(`pm uninstall --user 0 ${AUTO_PACKAGE_ID} 2>&1 || true`);
  if (out.trim()) logger(out.trim(), "dim");
  if (await packagePresent(AUTO_PACKAGE_ID)) {
    out = await shell(`pm uninstall ${AUTO_PACKAGE_ID} 2>&1 || true`);
    if (out.trim()) logger(out.trim(), "dim");
  }
  if (await packagePresent(AUTO_PACKAGE_ID)) {
    throw new Error(t("stillInstalled"));
  }
  logger(t("utilAutoUninstalled"), "ok");
  return true;
}
async function installWifiManagerAfterJeplay() {
  try {
    await installWifiManager({ logger: log });
  } catch (error) {
    log(t("wifiFail", { error: String(error?.message || error) }), "err");
  }
}
function b64DecodeUtf8(b64) {
  if (!b64) return "";
  const binary = atob(b64);
  const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
  return new TextDecoder().decode(bytes);
}
function parseApConfigRead(output) {
  const line = String(output || "").split(/\r?\n/).map((s) => s.trim()).filter((s) => s.startsWith(APCONFIG_READ_HEADER)).pop();
  if (!line) return null;
  const body = line.slice(APCONFIG_READ_HEADER.length);
  if (!body.startsWith("ok|")) return { error: body || "failed" };
  const parts = body.split("|");
  const ssidB64 = parts[1] || "";
  const passB64 = parts[2] || "";
  let ssid = "";
  let passphrase = "";
  try {
    ssid = b64DecodeUtf8(ssidB64);
    passphrase = b64DecodeUtf8(passB64);
  } catch {
    return { error: "base64 decode failed" };
  }
  if (!ssid) return { error: "empty ssid" };
  return {
    ssid,
    passphrase,
    security: Number(parts[3] ?? "1") || 1,
    ssidB64,
    passB64
  };
}
function hideSoftApPanel() {
  if (!softapPanel) return;
  softapPanel.hidden = true;
  if (softapSsidEl) softapSsidEl.textContent = "";
  if (softapPassEl) softapPassEl.textContent = "";
}
function showSoftApCredentials(creds) {
  if (!softapPanel || !softapSsidEl || !softapPassEl) return;
  softapSsidEl.textContent = creds.ssid;
  softapPassEl.textContent = creds.passphrase || t("openNetwork");
  softapPanel.hidden = false;
}
async function copyField(text, button) {
  try {
    await navigator.clipboard.writeText(text);
    const prev = button.textContent;
    button.textContent = t("copied");
    setTimeout(() => {
      button.textContent = prev;
    }, 1500);
  } catch {
    button.textContent = t("selectManually");
  }
}
function utilLog(line, kind = "") {
  if (!utilModalLog) {
    log(line, kind);
    return;
  }
  const span = document.createElement("span");
  if (kind) span.className = kind;
  span.textContent = `${line}
`;
  utilModalLog.appendChild(span);
  utilModalLog.scrollTop = utilModalLog.scrollHeight;
  log(line, kind);
}
function clearUtilLog() {
  if (utilModalLog) utilModalLog.textContent = "";
}
function closeUtilitiesModal() {
  resetDiagPanel();
  if (utilModal) utilModal.hidden = true;
}
async function openUtilitiesModal() {
  if (!adb) {
    log(t("utilNeedConnect"), "err");
    return;
  }
  if (!utilModal) return;
  clearUtilLog();
  utilModal.hidden = false;
  await refreshUtilityButtons();
}
async function packagePresent(pkg) {
  const out = await shell(`pm path ${pkg} 2>&1 || true`);
  return /package:/i.test(out);
}
async function packageState(pkg) {
  if (!await packagePresent(pkg)) return "missing";
  const disabled = await shell(`pm list packages -d ${pkg} 2>&1 || true`);
  if (disabled.includes(`package:${pkg}`)) return "disabled";
  const enabled = await shell(`pm list packages -e ${pkg} 2>&1 || true`);
  if (enabled.includes(`package:${pkg}`)) return "enabled";
  const dump = await shell(`dumpsys package ${pkg} 2>&1 || true`);
  if (/enabled=false|enabled=\[false\]|ceDataInode=.*enabled=0/i.test(dump)) return "disabled";
  if (/User 0:.*(disabled|HIDDEN)/i.test(dump) && !/User 0:.*enabled/i.test(dump)) return "disabled";
  return "enabled";
}
async function setPackageEnabled(pkg, enable) {
  if (enable) {
    let out2 = await shell(`pm enable --user 0 ${pkg} 2>&1 || true`);
    if (!/new state|enabled|Package .* new state: enabled/i.test(out2) && !/Success/i.test(out2)) {
      out2 = await shell(`pm enable ${pkg} 2>&1 || true`);
    }
    return out2;
  }
  let out = await shell(`pm disable-user --user 0 ${pkg} 2>&1 || true`);
  if (!/new state|disabled|Package .* new state: disabled/i.test(out) && !/Success/i.test(out)) {
    out = await shell(`pm disable ${pkg} 2>&1 || true`);
  }
  return out;
}
async function resolveMapsPackage() {
  for (const id of YANDEX_MAPS_PKGS) {
    if (await packagePresent(id)) return id;
  }
  return null;
}
function paintToggleButton(button, state, labels) {
  if (!button) return;
  if (state === "missing") {
    button.disabled = true;
    button.textContent = t("utilPkgMissing", { id: labels.missingId });
    button.dataset.action = "";
    return;
  }
  button.disabled = false;
  if (state === "enabled") {
    button.textContent = labels.disableLabel;
    button.dataset.action = "disable";
  } else {
    button.textContent = labels.enableLabel;
    button.dataset.action = "enable";
  }
}
function paintWifiUtilityButton(installed) {
  if (!utilWifiBtn) return;
  utilWifiBtn.disabled = false;
  if (installed) {
    utilWifiBtn.textContent = t("utilUninstallWifi");
    utilWifiBtn.dataset.action = "uninstall";
  } else {
    utilWifiBtn.textContent = t("utilInstallWifi");
    utilWifiBtn.dataset.action = "install";
  }
}
function paintAutoUtilityButton(installed) {
  if (!utilAutoBtn) return;
  utilAutoBtn.disabled = false;
  if (installed) {
    utilAutoBtn.textContent = t("utilUninstallAuto");
    utilAutoBtn.dataset.action = "uninstall";
  } else {
    utilAutoBtn.textContent = t("utilInstallAuto");
    utilAutoBtn.dataset.action = "install";
  }
}
async function refreshUtilityButtons() {
  if (!adb) return;
  const [carplay, drivelabs, turbodog, mapsId, wifiInstalled, autoInstalled] = await Promise.all([
    packageState(OEM_CARPLAY_PKG),
    packageState(DRIVELABS_NAVI_PKG),
    packageState(TURBODOG_PKG),
    resolveMapsPackage(),
    packagePresent(WIFI_PACKAGE_ID),
    packagePresent(AUTO_PACKAGE_ID)
  ]);
  paintToggleButton(utilCarplayBtn, carplay, {
    enableLabel: t("utilEnableCarplay"),
    disableLabel: t("utilDisableCarplay"),
    missingId: OEM_CARPLAY_PKG
  });
  paintToggleButton(utilDrivelabsBtn, drivelabs, {
    enableLabel: t("utilEnableDrivelabs"),
    disableLabel: t("utilDisableDrivelabs"),
    missingId: DRIVELABS_NAVI_PKG
  });
  paintToggleButton(utilTurbodogBtn, turbodog, {
    enableLabel: t("utilEnableTurbodog"),
    disableLabel: t("utilDisableTurbodog"),
    missingId: TURBODOG_PKG
  });
  paintWifiUtilityButton(wifiInstalled);
  paintAutoUtilityButton(autoInstalled);
  if (!mapsId) {
    paintToggleButton(utilMapsBtn, "missing", {
      enableLabel: t("utilEnableMaps"),
      disableLabel: t("utilDisableMaps"),
      missingId: YANDEX_MAPS_PKGS[0]
    });
  } else {
    const mapsState = await packageState(mapsId);
    if (utilMapsBtn) utilMapsBtn.dataset.pkg = mapsId;
    paintToggleButton(utilMapsBtn, mapsState, {
      enableLabel: t("utilEnableMaps"),
      disableLabel: t("utilDisableMaps"),
      missingId: mapsId
    });
  }
}
async function toggleUtilityPackage(pkg, enable, actionLabel) {
  utilLog(t("utilToggling", { action: actionLabel }), "dim");
  try {
    const out = await setPackageEnabled(pkg, enable);
    if (out.trim()) utilLog(out.trim(), "dim");
    const state = await packageState(pkg);
    if (enable && state !== "enabled" || !enable && state !== "disabled") {
      throw new Error(out.trim() || state);
    }
    utilLog(
      t("utilToggleOk", {
        id: pkg,
        state: enable ? t("utilStateOn") : t("utilStateOff")
      }),
      "ok"
    );
  } catch (error) {
    utilLog(t("utilToggleFail", { id: pkg, error: String(error?.message || error) }), "err");
  }
  await refreshUtilityButtons();
}
async function disableOemCarplayAfterInstall() {
  const state = await packageState(OEM_CARPLAY_PKG);
  if (state === "missing") {
    log(t("utilOemSkip", { id: OEM_CARPLAY_PKG }), "dim");
    return;
  }
  if (state === "disabled") {
    log(t("utilOemDisabled"), "ok");
    return;
  }
  log(t("utilDisablingOem", { id: OEM_CARPLAY_PKG }), "dim");
  const out = await setPackageEnabled(OEM_CARPLAY_PKG, false);
  if (out.trim()) log(out.trim(), "dim");
  const after = await packageState(OEM_CARPLAY_PKG);
  if (after === "disabled") log(t("utilOemDisabled"), "ok");
  else log(t("utilToggleFail", { id: OEM_CARPLAY_PKG, error: after }), "err");
}
async function disableTurbodogAfterInstall() {
  const state = await packageState(TURBODOG_PKG);
  if (state === "missing" || state === "disabled") {
    log(t("utilTurbodogSkip", { id: TURBODOG_PKG }), "dim");
    return;
  }
  log(t("utilDisablingTurbodog", { id: TURBODOG_PKG }), "dim");
  const out = await setPackageEnabled(TURBODOG_PKG, false);
  if (out.trim()) log(out.trim(), "dim");
  const after = await packageState(TURBODOG_PKG);
  if (after === "disabled") log(t("utilTurbodogDisabled"), "ok");
  else log(t("utilToggleFail", { id: TURBODOG_PKG, error: after }), "err");
}
async function enableOemCarplayAfterUninstall() {
  const state = await packageState(OEM_CARPLAY_PKG);
  if (state === "missing") {
    log(t("utilOemSkip", { id: OEM_CARPLAY_PKG }), "dim");
    return;
  }
  if (state === "enabled") {
    log(t("utilOemEnabled"), "ok");
    return;
  }
  log(t("utilEnablingOem", { id: OEM_CARPLAY_PKG }), "dim");
  const out = await setPackageEnabled(OEM_CARPLAY_PKG, true);
  if (out.trim()) log(out.trim(), "dim");
  const after = await packageState(OEM_CARPLAY_PKG);
  if (after === "enabled") log(t("utilOemEnabled"), "ok");
  else log(t("utilToggleFail", { id: OEM_CARPLAY_PKG, error: after }), "err");
}
async function installedJeplayApkPath() {
  const info = installedPackage || await probeInstalledPackage();
  return info?.path || null;
}
async function pullRemoteFileBytes(remotePath) {
  const sync = await adb.sync();
  try {
    const stream = sync.read(remotePath);
    const reader = stream.getReader();
    const chunks = [];
    let total = 0;
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value?.byteLength) {
        chunks.push(value);
        total += value.byteLength;
        if (total > 8 * 1024 * 1024) throw new Error("file too large");
      }
    }
    const out = new Uint8Array(total);
    let offset = 0;
    for (const chunk of chunks) {
      out.set(chunk, offset);
      offset += chunk.byteLength;
    }
    return out;
  } finally {
    try {
      if (typeof sync.dispose === "function") await sync.dispose();
      else if (typeof sync.close === "function") await sync.close();
    } catch (_) {
    }
  }
}
async function pullRemoteText(remotePath) {
  const bytes = await pullRemoteFileBytes(remotePath);
  return new TextDecoder("utf-8", { fatal: false }).decode(bytes);
}
async function findNewestReportPath() {
  const script = [
    "for d in /sdcard/Download/DiPlay /storage/emulated/0/Download/DiPlay",
    " /data/user/0/ru.jeplay.app/files/diagnostic-reports",
    " /storage/emulated/0/Android/data/ru.jeplay.app/files/diagnostic-reports; do",
    '  [ -d "$d" ] || continue',
    '  f=$(ls -t "$d"/DiPlay-*.txt "$d"/*.txt 2>/dev/null | head -1)',
    '  [ -n "$f" ] && echo "$f" && exit 0',
    "done",
    "exit 0"
  ].join("\n");
  const out = await runViaTempScript(script);
  const line = out.split(/\r?\n/).map((s) => s.trim()).find((s) => s.startsWith("/") && s.endsWith(".txt"));
  return line || null;
}
async function collectDiagnosticReportText() {
  const chunk = await pullLogcatDiagnosticsChunk();
  if (chunk && chunk.replace(/\s+/g, "").length > 40) return chunk;
  const newest = await findNewestReportPath();
  if (newest) {
    utilLog(`report file: ${newest}`, "dim");
    const text = await pullRemoteText(newest);
    if (text?.trim()) return text;
  }
  return null;
}
async function pullLogcatDiagnosticsChunk() {
  const script = [
    "#!/system/bin/sh",
    'echo "=== logcat $(date) ==="',
    "getprop ro.product.model",
    "getprop ro.build.display.id",
    "pm path ru.jeplay.app 2>&1 || true",
    "pm path com.desaysv.vehicle.carplayapp 2>&1 || true",
    "pm path com.astrob.turbodog 2>&1 || true",
    // CONNECTION_DIAGNOSTIC goes to Log.i(\"xcertplay-usb\", …); other DiPlay-* tags too.
    'logcat -d -v time -t 6000 2>/dev/null | grep -E "xcertplay|DiPlay|CONNECTION_DIAGNOSTIC|JAECOO|SoftAP|ru\\.jeplay|BluetoothSocket|iAP2" || true'
  ].join("\n");
  return await runViaTempScript(script);
}
async function uploadReportPayload(text, source, analysis = "") {
  const serialOut = await shell("getprop ro.serialno 2>&1 || true");
  const serial = serialOut.trim().split(/\r?\n/)[0] || "";
  const version = installedPackage?.versionName || "";
  return debugPost("report-upload.php", {
    text,
    serial,
    version,
    source,
    session: debugSessionId || "",
    analysis: analysis || ""
  });
}
async function sendDiagnosticReportToServer() {
  utilLog(t("utilReportCollect"), "dim");
  const text = await collectDiagnosticReportText();
  if (!text) throw new Error(t("utilReportEmpty"));
  utilLog(t("utilReportUpload"), "dim");
  const data = await uploadReportPayload(text, "installer-utilities");
  utilLog(
    t("utilReportOk", {
      id: data.id || "?",
      kb: (Number(data.bytes || text.length) / 1024).toFixed(0)
    }),
    "ok"
  );
  const code = data.tellDeveloper || data.session || data.id;
  if (debugSessionId) utilLog(t("utilDiagSendOk", { code }), "ok");
  else utilLog(t("utilDiagSendNeedSession", { id: data.id || "?" }), "dim");
}
function stopDiagCollection() {
  if (diagState.timer) {
    clearInterval(diagState.timer);
    diagState.timer = null;
  }
  diagState.running = false;
}
function resetDiagPanel() {
  stopDiagCollection();
  diagState.chunks = [];
  diagState.result = null;
  diagState.text = "";
  if (utilDiagPanel) utilDiagPanel.hidden = true;
  if (utilDiagProgress) utilDiagProgress.hidden = true;
  if (utilDiagFinish) utilDiagFinish.hidden = true;
  if (utilDiagSend) utilDiagSend.hidden = true;
  if (utilDiagResult) {
    utilDiagResult.hidden = true;
    utilDiagResult.innerHTML = "";
  }
  if (utilDiagStatus) utilDiagStatus.textContent = "";
}
function showDiagResult(result) {
  if (!utilDiagResult) return;
  const steps = (result.steps || []).map((step) => `<li>${escapeHtml(step)}</li>`).join("");
  utilDiagResult.innerHTML = `
    <h4>${escapeHtml(t("utilDiagReason"))}: ${escapeHtml(result.title)}</h4>
    <p>${escapeHtml(result.detail)}</p>
    <div><strong>${escapeHtml(t("utilDiagWhatToDo"))}</strong></div>
    <ol>${steps}</ol>
    <span class="util-diag-code">${escapeHtml(result.code)}</span>
  `;
  utilDiagResult.hidden = false;
}
function escapeHtml(value) {
  return String(value).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}
async function startConnectionDiagnostics() {
  if (!adb) throw new Error(t("utilNeedConnect"));
  if (!utilDiagPanel) return;
  resetDiagPanel();
  utilDiagPanel.hidden = false;
  if (utilDiagProgress) utilDiagProgress.hidden = false;
  if (utilDiagFinish) {
    utilDiagFinish.hidden = false;
    utilDiagFinish.disabled = false;
    utilDiagFinish.textContent = t("utilDiagFinish");
  }
  if (utilDiagSend) utilDiagSend.hidden = true;
  const info = installedPackage || await probeInstalledPackage();
  if (!info) {
    if (utilDiagStatus) utilDiagStatus.textContent = t("utilDiagNoJeplay");
    if (utilDiagProgress) utilDiagProgress.hidden = true;
    if (utilDiagFinish) utilDiagFinish.hidden = true;
    utilLog(t("utilDiagNoJeplay"), "err");
    return;
  }
  if (utilDiagStatus) utilDiagStatus.textContent = t("utilDiagCollecting");
  utilLog(t("utilDiagCollecting"), "dim");
  diagState.running = true;
  diagState.chunks = [];
  const collectOnce = async () => {
    if (!diagState.running || !adb) return;
    try {
      const chunk = await pullLogcatDiagnosticsChunk();
      if (chunk?.trim()) diagState.chunks.push(chunk.trim());
      const text = diagState.chunks.join("\n\n");
      const kb = (new TextEncoder().encode(text).byteLength / 1024).toFixed(0);
      if (utilDiagStatus) {
        utilDiagStatus.textContent = t("utilDiagCollectTick", {
          n: diagState.chunks.length,
          kb
        });
      }
    } catch (error) {
      utilLog(String(error?.message || error), "err");
    }
  };
  await collectOnce();
  diagState.timer = setInterval(() => {
    collectOnce().catch(() => {
    });
  }, 2500);
}
async function finishConnectionDiagnostics() {
  if (!diagState.running && !diagState.chunks.length && !diagState.text) {
    await startConnectionDiagnostics();
  }
  stopDiagCollection();
  if (utilDiagProgress) utilDiagProgress.hidden = true;
  if (utilDiagFinish) utilDiagFinish.disabled = true;
  if (utilDiagStatus) utilDiagStatus.textContent = t("utilDiagAnalyzing");
  utilLog(t("utilDiagAnalyzing"), "dim");
  try {
    const chunk = await pullLogcatDiagnosticsChunk();
    if (chunk?.trim()) diagState.chunks.push(chunk.trim());
  } catch (_) {
  }
  const text = diagState.chunks.join("\n\n");
  diagState.text = text;
  const result = analyzeConnectionLogs(text, LANG);
  diagState.result = result;
  showDiagResult(result);
  if (utilDiagSend) {
    utilDiagSend.hidden = false;
    utilDiagSend.disabled = false;
    utilDiagSend.textContent = t("utilDiagSend");
  }
  if (utilDiagStatus) utilDiagStatus.textContent = t("utilDiagDoneTitle");
  utilLog(`${result.title} [${result.code}]`, "ok");
}
async function sendConnectionDiagLogs() {
  if (!diagState.text) throw new Error(t("utilReportEmpty"));
  utilLog(t("utilReportUpload"), "dim");
  const analysis = diagState.result ? `${diagState.result.code}
${diagState.result.title}
${diagState.result.detail}
${(diagState.result.steps || []).map((s, i) => `${i + 1}. ${s}`).join("\n")}` : "";
  const data = await uploadReportPayload(diagState.text, "installer-connection-diag", analysis);
  const code = data.tellDeveloper || data.session || data.id || "?";
  if (debugSessionId || data.session) {
    utilLog(t("utilDiagSendOk", { code }), "ok");
    if (utilDiagStatus) utilDiagStatus.textContent = t("utilDiagSendOk", { code });
  } else {
    utilLog(t("utilDiagSendNeedSession", { id: data.id || "?" }), "dim");
  }
}
async function rereadHotspotPassword() {
  utilLog(t("utilReadingHotspot"), "dim");
  const apkPath = await installedJeplayApkPath();
  if (!apkPath) throw new Error(t("packageNotFound"));
  const softAp = await readAndSeedSoftAp(apkPath);
  if (!softAp) {
    utilLog(t("utilHotspotFail", { error: t("noResponse") }), "err");
    return;
  }
  utilLog(
    t("utilHotspotOk", {
      ssid: softAp.ssid,
      pass: softAp.passphrase || t("openNetwork")
    }),
    "ok"
  );
}
async function readAndSeedSoftAp(apkPath) {
  hideSoftApPanel();
  const quotedApk = `'${apkPath.replace(/'/g, `'"'"'`)}'`;
  const command = `CLASSPATH=${quotedApk} app_process /system/bin ${HOTSPOT_HELPER_CLASS} apconfig-read 2>&1 || true`;
  log(t("readingSoftAp"), "dim");
  const output = await shell(command);
  const trimmed = output.trim();
  if (trimmed) log(trimmed.split(/\r?\n/).slice(-6).join("\n"), "dim");
  const parsed = parseApConfigRead(output);
  if (!parsed || parsed.error) {
    log(t("softApUnread", { error: parsed?.error || t("noResponse") }), "dim");
    return null;
  }
  log(`SoftAP: ${parsed.ssid}`, "ok");
  showSoftApCredentials(parsed);
  const importBody = [
    "DIPLAY_SOFTAP_IMPORT_V1",
    `ssid_b64=${parsed.ssidB64}`,
    `pass_b64=${parsed.passB64}`,
    `security=${parsed.security}`,
    ""
  ].join("\n");
  await pushBuffer(new TextEncoder().encode(importBody), SOFTAP_IMPORT_PATH);
  log(t("softApWritten", { path: SOFTAP_IMPORT_PATH }), "ok");
  return parsed;
}
async function installLatest({ uninstallFirst = false } = {}) {
  if (!adb) throw new Error(t("connectFirst"));
  trackGoal("install_click", { uninstallFirst: Boolean(uninstallFirst) });
  finalBanner.className = "final-banner";
  finalBanner.textContent = "";
  hideSoftApPanel();
  setStatus(uninstallFirst ? t("reinstalling") : t("installing"), "busy");
  actionBtn.disabled = true;
  if (reinstallBtn) reinstallBtn.disabled = true;
  if (uninstallFirst) {
    const current = installedPackage || await probeInstalledPackage();
    if (current) await uninstallInstalledPackage();
    else log(t("nothingToUninstall"), "dim");
  }
  const { version, buffer: buffer2 } = await fetchLatestRelease();
  await pushAndInstall(buffer2);
  await grantPermissions();
  const check = await shell(`pm path ${PACKAGE_ID} 2>&1 || true`);
  log(check.trim() || t("packageMissing"));
  if (!/package:/i.test(check)) {
    throw new Error(t("packageNotFound"));
  }
  const apkPath = check.split(/\r?\n/).map((s) => s.trim()).find((s) => /^package:/i.test(s))?.replace(/^package:/i, "")?.trim();
  let softAp = null;
  if (apkPath) {
    softAp = await readAndSeedSoftAp(apkPath);
  }
  await disableOemCarplayAfterInstall();
  await disableTurbodogAfterInstall();
  await installWifiManagerAfterJeplay();
  setStatus(t("done"), "ok");
  const softApHint = softAp ? t("softApOk", { ssid: softAp.ssid }) : t("softApFail");
  const modeHint = uninstallFirst ? t("reinstalled") : t("installedWord");
  showFinal(true, `JePlay ${version} ${modeHint}.${softApHint}`);
  log(t("success", { version }), "ok");
  trackGoal("install_success", { version, uninstallFirst: Boolean(uninstallFirst) });
  await refreshInstalledPackageUi();
}
async function runInstallAction(options = {}) {
  if (busy) return;
  busy = true;
  actionBtn.disabled = true;
  if (reinstallBtn) reinstallBtn.disabled = true;
  if (utilitiesBtn) utilitiesBtn.disabled = true;
  try {
    if (!adb) await connectDevice();
    else await installLatest(options);
  } catch (error) {
    const message = String(error?.message || error);
    setStatus(message, "err");
    log(message, "err");
    if (adb) {
      showFinal(false, t("installError", { message }));
      await refreshInstalledPackageUi().catch(() => {
      });
    } else {
      hideExistingPanel();
    }
    console.error(error);
  } finally {
    busy = false;
    setConnectedUi(Boolean(adb));
  }
}
$("copy-softap-ssid")?.addEventListener("click", () => {
  const text = softapSsidEl?.textContent?.trim();
  if (text) copyField(text, $("copy-softap-ssid"));
});
$("copy-softap-pass")?.addEventListener("click", () => {
  const text = softapPassEl?.textContent?.trim();
  if (text && text !== t("openNetwork")) copyField(text, $("copy-softap-pass"));
});
actionBtn.addEventListener("click", () => runInstallAction({ uninstallFirst: false }));
reinstallBtn?.addEventListener("click", () => {
  if (!adb || !installedPackage) return;
  runInstallAction({ uninstallFirst: true });
});
utilitiesBtn?.addEventListener("click", () => {
  if (!adb || busy) return;
  openUtilitiesModal().catch((error) => {
    utilLog(String(error?.message || error), "err");
  });
});
utilModal?.querySelectorAll("[data-util-close]").forEach((el) => {
  el.addEventListener("click", () => closeUtilitiesModal());
});
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape" && utilModal && !utilModal.hidden) closeUtilitiesModal();
});
utilCarplayBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  const enable = utilCarplayBtn.dataset.action === "enable";
  busy = true;
  try {
    await toggleUtilityPackage(
      OEM_CARPLAY_PKG,
      enable,
      enable ? t("utilEnableCarplay") : t("utilDisableCarplay")
    );
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilDrivelabsBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  const enable = utilDrivelabsBtn.dataset.action === "enable";
  busy = true;
  try {
    await toggleUtilityPackage(
      DRIVELABS_NAVI_PKG,
      enable,
      enable ? t("utilEnableDrivelabs") : t("utilDisableDrivelabs")
    );
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilMapsBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  const pkg = utilMapsBtn.dataset.pkg || YANDEX_MAPS_PKGS[0];
  const enable = utilMapsBtn.dataset.action === "enable";
  busy = true;
  try {
    await toggleUtilityPackage(
      pkg,
      enable,
      enable ? t("utilEnableMaps") : t("utilDisableMaps")
    );
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilTurbodogBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  const enable = utilTurbodogBtn.dataset.action === "enable";
  busy = true;
  try {
    await toggleUtilityPackage(
      TURBODOG_PKG,
      enable,
      enable ? t("utilEnableTurbodog") : t("utilDisableTurbodog")
    );
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilWifiBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  const action = utilWifiBtn.dataset.action;
  busy = true;
  utilWifiBtn.disabled = true;
  try {
    if (action === "uninstall") {
      await uninstallWifiManager({ logger: utilLog });
    } else {
      const version = await installWifiManager({ logger: utilLog });
      utilLog(t("utilWifiInstalled", { version }), "ok");
    }
  } catch (error) {
    utilLog(t("utilWifiFail", { error: String(error?.message || error) }), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
    await refreshUtilityButtons().catch(() => {
    });
  }
});
utilAutoBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  const action = utilAutoBtn.dataset.action;
  busy = true;
  utilAutoBtn.disabled = true;
  try {
    if (action === "uninstall") {
      await uninstallAutomatizator({ logger: utilLog });
    } else {
      const version = await installAutomatizator({ logger: utilLog });
      utilLog(t("utilAutoInstalled", { version }), "ok");
    }
  } catch (error) {
    utilLog(t("utilAutoFail", { error: String(error?.message || error) }), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
    await refreshUtilityButtons().catch(() => {
    });
  }
});
utilHotspotBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  busy = true;
  try {
    await rereadHotspotPassword();
  } catch (error) {
    utilLog(t("utilHotspotFail", { error: String(error?.message || error) }), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilDiagBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  busy = true;
  try {
    await startConnectionDiagnostics();
  } catch (error) {
    utilLog(String(error?.message || error), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilDiagFinish?.addEventListener("click", async () => {
  if (!adb || busy) return;
  busy = true;
  try {
    await finishConnectionDiagnostics();
  } catch (error) {
    utilLog(String(error?.message || error), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilDiagSend?.addEventListener("click", async () => {
  if (!adb || busy) return;
  busy = true;
  try {
    await sendConnectionDiagLogs();
  } catch (error) {
    utilLog(t("utilReportFail", { error: String(error?.message || error) }), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
utilReportBtn?.addEventListener("click", async () => {
  if (!adb || busy) return;
  busy = true;
  try {
    await sendDiagnosticReportToServer();
  } catch (error) {
    utilLog(t("utilReportFail", { error: String(error?.message || error) }), "err");
  } finally {
    busy = false;
    setConnectedUi(true);
  }
});
disconnectBtn.addEventListener("click", async () => {
  if (busy) return;
  busy = true;
  try {
    await disconnectDevice();
  } finally {
    busy = false;
  }
});
if (!window.isSecureContext) {
  setStatus(t("openHttps"), "err");
  log(t("fileProtocol"), "err");
}
refreshPassword();
