import React, { useState, useEffect } from 'react';

const ProtectedValue = ({ value, hidden }: { value: string | number, hidden: boolean }) => {
  if (hidden) {
    return <span>••••••</span>;
  }
  return <span>{value}</span>;
};

export default ProtectedValue;
