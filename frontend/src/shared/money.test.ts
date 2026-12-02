import { describe, expect, it } from 'vitest';

import { formatXof } from '@/shared/money';

describe('formatXof', () => {
  it('formats whole XOF amounts for Senegal', () => {
    expect(formatXof(2_000_000)).toMatch(/2[\s\u00a0\u202f]?000[\s\u00a0\u202f]?000/);
    expect(formatXof(2_000_000)).toMatch(/F/);
  });

  it('keeps zero', () => {
    expect(formatXof(0)).toMatch(/0/);
  });
});
