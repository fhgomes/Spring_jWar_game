import type { ComponentType } from 'react';
import { Circle, Sparkles, Square, Triangle } from 'lucide-react';
import type { CardShape } from '@/types/api';

export const SHAPE_ICONS: Record<CardShape, ComponentType<{ className?: string }>> = {
  CIRCLE: Circle,
  TRIANGLE: Triangle,
  SQUARE: Square,
  JOKER: Sparkles,
};
