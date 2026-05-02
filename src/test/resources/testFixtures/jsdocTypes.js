/**
 * @typedef {Object} Book
 * @property {string} title
 * @property {string} author
 * @property {number} year
 */

/**
 * @template T
 * @returns {T}
 */
function getItem() {
  // @ts-ignore — stub for testing
  return /** @type {*} */ ({});
}

/**
 * The `result` variable below should resolve to type `Book`, not `any`.
 * The JSDoc `@type {ReturnType<typeof getItem<Book>>}` uses:
 *   - ReturnType<> utility type
 *   - typeof to get the function signature
 *   - <Book> instantiation expression (TS 4.7+)
 */
function getBook() {
  /** @type {ReturnType<typeof getItem<Book>>} */
  const result = getItem();

  return { result };
}

// --- Additional test patterns ---

/** @type {Book} */
const directBook = { title: "Dune", author: "Herbert", year: 1965 };

/** @type {Pick<Book, 'title' | 'author'>} */
const partialBook = { title: "Dune", author: "Herbert" };

/** @type {Array<Book>} */
const bookList = [directBook];

/**
 * @param {Book} book
 * @returns {string}
 */
function formatBook(book) {
  return `${book.title} by ${book.author} (${book.year})`;
}

