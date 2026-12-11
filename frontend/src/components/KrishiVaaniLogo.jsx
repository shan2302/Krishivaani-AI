export function KrishiVaaniMark({ size = 32, className = '' }) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 32 32"
      width={size}
      height={size}
      fill="none"
      className={className}
      aria-hidden="true"
    >
      <rect width="32" height="32" rx="8" fill="#1b4d34" />
      <path
        d="M8.5 21.5 C8.5 13.5 11.5 9 17.5 9 C17.5 15 14.5 20.5 8.5 21.5 Z"
        stroke="#f6f5f0"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path d="M6.5 23.5 Q9.5 20 13.5 14.5" stroke="#f6f5f0" strokeWidth="2" strokeLinecap="round" />
      <path d="M20.2 13.2 A4.5 4.5 0 0 1 20.2 18.8" stroke="#f6f5f0" strokeWidth="2" strokeLinecap="round" />
      <path d="M23 10.6 A8 8 0 0 1 23 21.4" stroke="#f6f5f0" strokeWidth="2" strokeLinecap="round" />
    </svg>
  );
}

export function KrishiVaaniLogo({ height = 34, className = '' }) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 168 36"
      height={height}
      fill="none"
      role="img"
      aria-label="KrishiVaani"
      className={className}
    >
      <g transform="translate(0, 2)">
        <rect width="32" height="32" rx="8" fill="#1b4d34" />
        <path
          d="M8.5 21.5 C8.5 13.5 11.5 9 17.5 9 C17.5 15 14.5 20.5 8.5 21.5 Z"
          stroke="#f6f5f0"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <path d="M6.5 23.5 Q9.5 20 13.5 14.5" stroke="#f6f5f0" strokeWidth="2" strokeLinecap="round" />
        <path d="M20.2 13.2 A4.5 4.5 0 0 1 20.2 18.8" stroke="#f6f5f0" strokeWidth="2" strokeLinecap="round" />
        <path d="M23 10.6 A8 8 0 0 1 23 21.4" stroke="#f6f5f0" strokeWidth="2" strokeLinecap="round" />
      </g>

      <text
        x="42"
        y="24.5"
        fill="currentColor"
        fontFamily="Inter, system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif"
        fontSize="20"
        fontWeight="600"
        letterSpacing="-0.03em"
      >
        KrishiVaani
      </text>
    </svg>
  );
}
