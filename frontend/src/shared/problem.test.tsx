import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { ApiError } from '@/app/api/client';
import { ProblemPanel } from '@/shared/ui';

describe('ProblemPanel', () => {
  it('shows the stable business code from a ProblemDetail', () => {
    render(
      <ProblemPanel
        error={new ApiError(403, { code: 'SELF_APPROVAL', detail: 'Auto-validation interdite' })}
      />,
    );

    expect(screen.getByRole('alert')).toHaveTextContent('SELF_APPROVAL');
    expect(screen.getByRole('alert')).toHaveTextContent('Auto-validation interdite');
  });
});
