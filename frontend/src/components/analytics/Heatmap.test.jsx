import React from 'react';
import { render, screen, fireEvent } from '@testing-library/react';
import Heatmap from '../../components/analytics/Heatmap';

// Sample mock heatmap DTO matching the backend shape
const mockHeatmapData = {
  averageUtilizationRate: 42.5,
  matrix: [
    // Day 1 (Monday)
    ...Array.from({ length: 24 }, (_, hour) => ({
      dayOfWeek: 1,
      dayName: 'Monday',
      hour,
      utilizationScore: hour % 4 === 0 ? 0 : (hour % 5) * 20, // varied scores
      intensityLevel: Math.min(4, Math.floor((hour % 5) * 20 / 25)),
      usageMinutes: hour * 10,
      bookingCount: hour % 3,
    })),
    // Day 2 (Tuesday) – all closed slots (null score)
    ...Array.from({ length: 24 }, (_, hour) => ({
      dayOfWeek: 2,
      dayName: 'Tuesday',
      hour,
      utilizationScore: null,
      intensityLevel: null,
      usageMinutes: 0,
      bookingCount: 0,
    })),
  ],
};

describe('Heatmap component', () => {
  test('shows loading state when loading prop is true', () => {
    render(<Heatmap heatmapData={null} loading />);
    expect(screen.getByText(/Loading 7×24 utilization heatmap matrix…/i)).toBeInTheDocument();
  });

  test('renders heat‑map grid and tooltip details', () => {
    render(<Heatmap heatmapData={mockHeatmapData} loading={false} />);

    // Header should be present
    expect(screen.getByRole('heading', { name: /7×24 Utilization Intensity Heatmap/i })).toBeInTheDocument();

    // Verify a few cells exist – Monday hour 0 (open) and Tuesday hour 5 (closed)
    const mondayHour0 = screen.getByTitle(/Monday 00:00 - 0%/i);
    expect(mondayHour0).toBeInTheDocument();
    const tuesdayHour5 = screen.getByTitle(/Tuesday 05:00 - Closed/i);
    expect(tuesdayHour5).toBeInTheDocument();

    // Hover over an open cell and check tooltip text updates
    fireEvent.mouseEnter(mondayHour0);
    const tooltip = screen.getByText(/Monday 00:00: Utilization/i);
    expect(tooltip).toBeInTheDocument();
    expect(tooltip).toHaveTextContent('0%');

    // Hover out clears tooltip (shows default message)
    fireEvent.mouseLeave(mondayHour0);
    expect(screen.getByText(/Hover over any hourly cell to inspect utilization details/i)).toBeInTheDocument();
  });
});

